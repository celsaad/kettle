package com.casco.kettle.ios

import com.casco.kettle.domain.RunnerCommand
import com.casco.kettle.domain.RunnerCue
import com.casco.kettle.domain.RunnerStart
import com.casco.kettle.domain.RunnerStep
import com.casco.kettle.domain.SessionParams
import com.casco.kettle.shell.files.StoragePaths
import com.casco.kettle.shell.runner.AwayAlert
import com.casco.kettle.shell.runner.LaunchRecovery
import com.casco.kettle.shell.runner.Leave
import com.casco.kettle.shell.runner.RecoveryState
import com.casco.kettle.shell.runner.RunnerHost
import com.casco.kettle.shell.runner.RunnerView
import com.casco.kettle.shell.runner.StepEndTitle
import com.casco.kettle.shell.runner.wallClock
import com.casco.kettle.storage.listFileNames
import com.casco.kettle.storage.readText
import com.casco.kettle.storage.writeAtomically
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUUID
import platform.posix.usleep
import kotlin.concurrent.Volatile
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.test.fail

/** iOS's host of a session, on its real queue and a clock the tests can move on. */
@OptIn(ExperimentalForeignApi::class)
class IosRunnerTest {
    private val root = NSTemporaryDirectory() + NSUUID().UUIDString
    private val paths = StoragePaths(root)
    private val stateDir = "$root/runner"
    private val sounds = HeardSounds()
    private val ahead = KeptAlerts()

    /** How much further on the runner's clock is than the queue's, as after a sleep. */
    @Volatile private var skippedMs = 0L

    private val loop = QueueLoop()
    private val runner = runner(loop)

    private fun runner(loop: QueueLoop) =
        IosRunner(paths, stateDir, loop, sounds, QueueLoop(), ahead) { wallClock() + skippedMs }

    private val running get() = assertIs<RunnerView.Running>(RunnerHost.view.value)

    init {
        writeAtomically(paths.library, LIBRARY)
    }

    @AfterTest
    fun clear() {
        runner.returned()
        (RunnerHost.view.value as? RunnerView.Running)?.let {
            runner.controls.send(RunnerCommand.Finish(it.snapshot.visit))
        }
        runner.controls.leave()
        until { RunnerHost.session == null }
        runner.controls.dismiss()
        LaunchRecovery.answered()
        NSFileManager.defaultManager.removeItemAtPath(root, error = null)
    }

    private fun start(workout: String = "press") {
        runner.controls.open(RunnerStart.Planned(SessionParams.Workout(workout)))
        until { RunnerHost.view.value is RunnerView.CountingIn }
        // Past the count-in, by the way back from being away.
        runner.left()
        skippedMs += 3_000
        runner.returned()
        until { RunnerHost.view.value is RunnerView.Running }
    }

    private fun log() = runner.controls.send(RunnerCommand.Advance(running.snapshot.visit))

    @Test
    fun `counts in aloud`() {
        runner.controls.open(RunnerStart.Planned(SessionParams.Workout("press")))
        until { sounds.heard.isNotEmpty() }
        assertEquals(listOf(RunnerCue.TICK), sounds.heard)
        assertEquals(1, sounds.loads)
    }

    /** iOS takes fifteen seconds to give up on a speaker that won't start. */
    @Test
    fun `a speaker that hangs never holds up the session`() {
        sounds.hangMs = 4_000
        runner.controls.open(RunnerStart.Planned(SessionParams.Workout("press")))
        until { RunnerHost.view.value is RunnerView.CountingIn }
        // The count-in's own three seconds, with its first tick still stuck.
        until { RunnerHost.view.value is RunnerView.Running }
        assertEquals(emptyList(), sounds.heard)
        // The stuck tick has read its own hang; the ones behind it would sound at once.
        sounds.hangMs = 0
        until { sounds.heard.isNotEmpty() }
        usleep(300_000u)
        assertEquals(listOf(RunnerCue.TICK), sounds.heard, "Cues that waited were played late")
    }

    @Test
    fun `a cue that waited is skipped and the next is heard`() {
        val loop = QueueLoop()
        val cues = CuesApart(sounds, loop, ::wallClock)
        sounds.hangMs = 400
        cues.play(RunnerCue.TICK)
        cues.play(RunnerCue.MILESTONE)
        loop.settle()
        sounds.hangMs = 0
        // And one whose speaker is slow to be given back.
        sounds.readyMs = 400
        cues.play(RunnerCue.MILESTONE)
        loop.settle()
        sounds.readyMs = 0
        cues.play(RunnerCue.EXERCISE_CHANGE)
        loop.settle()
        assertEquals(listOf(RunnerCue.TICK, RunnerCue.EXERCISE_CHANGE), sounds.heard)
        // Not for the one already late: asking can take fifteen seconds, and a backlog would each ask.
        assertEquals(3, sounds.asked, "A late cue asked for the speaker")
    }

    @Test
    fun `a rest that ends while the app is away is logged at its length`() {
        start()
        log()
        until { running.snapshot.step is RunnerStep.Rest }
        sounds.heard.clear()

        runner.left()
        val file = listFileNames(stateDir).single { it.endsWith(".json") }
        assertTrue("\"stepIndex\":1" in readText("$stateDir/$file"), "The state file isn't at the rest")
        skippedMs += 600_000
        runner.returned()
        until { running.snapshot.step is RunnerStep.Reps }
        assertTrue("rest_taken_sec: 60" in session(), session())
        // Once by the start, which goes away and back too. After any sound of the return's.
        until { sounds.activations > 1 }
        assertEquals(emptyList(), sounds.heard)
    }

    /** The one the engine would sound last, as Android does on a late wake: the change to the next exercise. */
    @Test
    fun `an exercise that ends while the app is away hands over with no sound`() {
        start("hold")
        sounds.heard.clear()
        runner.left()
        skippedMs += 600_000
        runner.returned()
        until { running.snapshot.step is RunnerStep.Reps && sounds.activations > 1 }
        assertEquals(emptyList(), sounds.heard)
    }

    @Test
    fun `nothing runs while the app is away`() {
        start("short")
        log()
        until { running.snapshot.step is RunnerStep.Rest }
        runner.left()
        // Past the rest's one second, which the queue's own timer was set for.
        usleep(1_500_000u)
        assertIs<RunnerStep.Rest>(running.snapshot.step)
        runner.returned()
        until { running.snapshot.step is RunnerStep.Reps }
    }

    @Test
    fun `a finished session leaves its file and nothing else and another can start`() {
        start()
        runner.controls.send(RunnerCommand.Finish(running.snapshot.visit))
        until { RunnerHost.session == null }
        assertIs<RunnerView.Completed>(RunnerHost.view.value)
        assertTrue("ended_at" in session(), session())
        assertEquals(emptyList(), listFileNames(stateDir))
        runner.controls.dismiss()
        start()
    }

    @Test
    fun `leaving the count-in writes nothing`() {
        runner.controls.open(RunnerStart.Planned(SessionParams.Workout("press")))
        until { RunnerHost.view.value is RunnerView.CountingIn }
        assertEquals(Leave.GONE, runner.controls.leave())
        until { RunnerHost.session == null }
        assertEquals(RunnerView.Idle, RunnerHost.view.value)
        assertEquals(emptyList(), listFileNames(paths.sessions) + listFileNames(stateDir))
    }

    @Test
    fun `a workout that isn't there starts nothing and stops nothing after it`() {
        runner.controls.open(RunnerStart.Planned(SessionParams.Workout("gone")))
        // Asked until it's taken: one start at a time, and the first is still on its way to being refused.
        until {
            runner.controls.open(RunnerStart.Planned(SessionParams.Workout("press")))
            RunnerHost.view.value is RunnerView.CountingIn
        }
    }

    @Test
    fun `a session the app died under is asked about and picked up paused`() {
        start()
        log()
        until { running.snapshot.step is RunnerStep.Rest }
        runner.left()
        // As a new process finds it: the files, and nothing running.
        val file = listFileNames(stateDir).single { it.endsWith(".json") }
        val state = readText("$stateDir/$file")
        val written = listFileNames(paths.sessions).single()
        val session = readText("${paths.sessions}/$written")
        runner.returned()
        runner.controls.send(RunnerCommand.Finish(running.snapshot.visit))
        until { RunnerHost.session == null }
        runner.controls.dismiss()
        writeAtomically("$stateDir/$file", state)
        writeAtomically("${paths.sessions}/$written", session)

        val next = runner(QueueLoop())
        next.recoverAtLaunch()
        assertIs<RecoveryState.Asking>(LaunchRecovery.state.value)
        next.recovery.resume()
        until { LaunchRecovery.state.value == null }
        assertTrue(running.snapshot.clock.paused)
        assertIs<RunnerStep.Rest>(running.snapshot.step)
    }

    @Test
    fun `the last seconds of a rest are heard after a return`() {
        start()
        log()
        until { running.snapshot.step is RunnerStep.Rest }
        sounds.heard.clear()
        runner.left()
        skippedMs += 56_500
        runner.returned()
        until { sounds.heard.isNotEmpty() }
        assertEquals(RunnerCue.TICK, sounds.heard.first())
    }

    @Test
    fun `its state stays out of backups`() {
        runner.recoverAtLaunch()
        val values = NSURL.fileURLWithPath(stateDir).resourceValuesForKeys(listOf(NSURLIsExcludedFromBackupKey), null)
        assertEquals(true, values?.get(NSURLIsExcludedFromBackupKey))
    }

    /** With the limit at its default, 30 minutes. */
    @Test
    fun `what is ahead is handed over on leaving and taken back on return`() {
        start()
        assertEquals(emptyList(), ahead.waiting)
        log()
        until { running.snapshot.step is RunnerStep.Rest }
        runner.left()
        assertEquals(listOf(StepEndTitle.REST, null), ahead.waiting.map { it.step?.title })
        assertEquals(60.0, (ahead.waiting.first().at - ahead.now) / 1000.0, 1.0)
        assertTrue("left-at" in listFileNames(stateDir))
        runner.returned()
        assertEquals(emptyList(), ahead.waiting)
        until { "left-at" !in listFileNames(stateDir) }
    }

    @Test
    fun `a workout left past the limit has ended by the return`() {
        start()
        runner.left()
        skippedMs += 31 * 60_000
        runner.returned()
        until { RunnerHost.view.value is RunnerView.Completed }
        assertTrue("ended_at" in session(), session())
        until { listFileNames(stateDir).isEmpty() }
    }

    /** Leaves with the runner's queue held up for longer than leaving waits for it. */
    private fun leaveHeldUp() {
        loop.post { usleep(1_500_000u) }
        runner.left()
        assertEquals(0, ahead.scheduled, "The queue wasn't held up")
    }

    @Test
    fun `alerts scheduled only on the way back are taken back too`() {
        start()
        leaveHeldUp()
        runner.returned()
        until { ahead.scheduled > 0 }
        loop.settle()
        assertEquals(emptyList(), ahead.waiting)
    }

    @Test
    fun `a forgotten workout ends though the queue was held up as it was left`() {
        start()
        // On screen until then, as a runner is: hidden from the start, it would count from there.
        RunnerHost.setRunnerVisible(true)
        leaveHeldUp()
        skippedMs += 31 * 60_000
        runner.returned()
        until { RunnerHost.view.value is RunnerView.Completed }
    }

    @Test
    fun `a launch past the limit ends the workout and asks nothing`() {
        // Counted in by itself: this launch reads the real clock, which start() runs ahead of.
        runner.controls.open(RunnerStart.Planned(SessionParams.Workout("press")))
        until { RunnerHost.view.value is RunnerView.Running }
        runner.left()
        val kept = listFileNames(stateDir).associateWith { readText("$stateDir/$it") }
        assertTrue("left-at" in kept)
        val open = session()
        val name = listFileNames(paths.sessions).single()
        runner.returned()
        runner.controls.send(RunnerCommand.Finish(running.snapshot.visit))
        until { RunnerHost.session == null }
        runner.controls.dismiss()
        // The finish deletes left-at just after that, on the queue: not the copy put back here.
        loop.settle()
        kept.forEach { (file, text) -> writeAtomically("$stateDir/$file", text) }
        writeAtomically("${paths.sessions}/$name", open)

        RunnerHost.idleLimitOverrideMs = 1
        try {
            runner(QueueLoop()).recoverAtLaunch()
        } finally {
            RunnerHost.idleLimitOverrideMs = null
        }
        assertEquals(null, LaunchRecovery.state.value)
        assertTrue("ended_at" in session(), session())
        assertEquals(emptyList(), listFileNames(stateDir))
    }

    @Test
    fun `finishing takes back what is ahead`() {
        start()
        val cleared = ahead.cleared
        runner.controls.send(RunnerCommand.Finish(running.snapshot.visit))
        until { ahead.cleared > cleared }
    }

    @Test
    fun `a launch takes back what a dead process scheduled`() {
        runner.recoverAtLaunch()
        assertEquals(1, ahead.cleared)
    }

    private class KeptAlerts : AheadAlerts {
        @Volatile var waiting = emptyList<AwayAlert>()

        @Volatile var now = 0L

        @Volatile var cleared = 0

        @Volatile var scheduled = 0

        override fun schedule(
            alerts: List<AwayAlert>,
            now: Long,
        ) {
            scheduled++
            waiting = alerts
            this.now = now
        }

        override fun clear() {
            waiting = emptyList()
            cleared++
        }
    }

    private fun session() = readText("${paths.sessions}/${listFileNames(paths.sessions).single()}")

    private class HeardSounds : HostedSounds {
        val heard = mutableListOf<RunnerCue>()

        @Volatile var loads = 0

        @Volatile var activations = 0

        @Volatile var hangMs = 0

        @Volatile var readyMs = 0

        @Volatile var asked = 0

        override fun load() {
            loads++
        }

        override fun activate() {
            activations++
        }

        override fun ready() {
            asked++
            usleep((readyMs * 1_000).toUInt())
        }

        override fun on() = true

        override fun play(cue: RunnerCue) {
            usleep((hangMs * 1_000).toUInt())
            heard += cue
        }
    }
}

private fun until(condition: () -> Boolean) {
    repeat(500) {
        if (condition()) return
        usleep(10_000u)
    }
    fail("It never came: ${RunnerHost.view.value}")
}

private val LIBRARY =
    """
    version: 1
    exercises:
      - id: press
        name: Press
        type: reps
        config:
          sets: 3
          target_reps_min: 5
          target_reps_max: 5
          rest_sec: 60
      - id: dip
        name: Dip
        type: reps
        config:
          sets: 2
          target_reps_min: 5
          target_reps_max: 5
          rest_sec: 1
      - id: plank
        name: Plank
        type: timed_hold
        config:
          sets: 1
          hold_sec_min: 20
          hold_sec_max: 30
          rest_sec: 0
    workouts:
      - id: press
        name: Press
        blocks:
          - type: exercise
            exercise: press
      - id: hold
        name: Hold
        blocks:
          - type: exercise
            exercise: plank
          - type: exercise
            exercise: dip
      - id: short
        name: Short
        blocks:
          - type: exercise
            exercise: dip
    programs: []
    """.trimIndent()
