package com.casco.kettle.shell.runner

import com.casco.kettle.domain.AwaySchedule
import com.casco.kettle.domain.CircuitMember
import com.casco.kettle.domain.LoggedUnit
import com.casco.kettle.domain.PreviousSet
import com.casco.kettle.domain.Reslot
import com.casco.kettle.domain.RunnerCommand
import com.casco.kettle.domain.RunnerCue
import com.casco.kettle.domain.RunnerPlan
import com.casco.kettle.domain.RunnerRecovery
import com.casco.kettle.domain.RunnerStart
import com.casco.kettle.domain.RunnerStep
import com.casco.kettle.domain.Session
import com.casco.kettle.domain.SessionEntry
import com.casco.kettle.domain.SessionParams
import com.casco.kettle.domain.Slot
import com.casco.kettle.domain.SnapshotRead
import com.casco.kettle.domain.Workout
import com.casco.kettle.domain.WorkoutBlock
import com.casco.kettle.domain.buildSteps
import com.casco.kettle.domain.decodeRunnerSnapshot
import com.casco.kettle.domain.idleLimitMsOf
import com.casco.kettle.domain.isoInstant
import com.casco.kettle.domain.resumeRunner
import com.casco.kettle.domain.startRunner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * The running session as the service hosts it (#305): the count-in it owns, the session it starts
 * after, the timer it sleeps on, and what the screen is shown. The engine's rules are `:shared`'s
 * tests; these are about driving it on one thread and a clock.
 */
class RunnerSessionTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val loop = FakeRunnerLoop()
    private val written = mutableListOf<Session>()
    private val cues = mutableListOf<RunnerCue>()
    private val views = mutableListOf<RunnerView>()
    private var backups = 0
    private val adopted = mutableListOf<Pair<String, Double>>()
    private var failCues = false
    private var failClock = false
    private val stateFile by lazy { RunnerStateFile(folder.root.resolve("runner").path, loop, NO_LOG) }

    private var idleMinutes = 30
    private var failLimit = false

    private fun session(
        plan: RunnerPlan.Runnable = planOf(PLANK, PULLUPS),
        start: RunnerStart? = null,
    ) = RunnerSession(
        plan,
        start = start,
        loop = loop,
        now = {
            check(!failClock) { "no clock" }
            loop.now
        },
        effects =
            testEffects(
                stateFile,
                writeSession = { written += it },
                sounds =
                    object : CueSounds {
                        override fun on() = true

                        override fun play(cue: RunnerCue) {
                            check(!failCues) { "no speaker" }
                            cues += cue
                        }
                    },
                backUp = { backups++ },
                adopt = { id, kg -> adopted += id to kg },
            ),
        publish = { views += it },
        idleLimitMs = {
            check(!failLimit) { "no preferences" }
            idleLimitMsOf(idleMinutes)
        },
    )

    private val view get() = views.last()
    private val step get() = (view as RunnerView.Running).snapshot.step

    @Test
    fun `counts in 3, 2, 1 before the session, writing nothing until it ends`() {
        session().begin()
        assertTrue(view is RunnerView.CountingIn)
        loop.advanceBy(2999)
        assertTrue(written.isEmpty())
        assertFalse(stateFile.written())

        loop.advanceBy(1)
        assertEquals(listOf(RunnerCue.TICK, RunnerCue.TICK, RunnerCue.TICK, RunnerCue.EXERCISE_CHANGE), cues)
        assertEquals(1, written.size)
        assertTrue(stateFile.written())
        assertTrue(step is RunnerStep.Hold)
    }

    @Test
    fun `leaves during the count-in with no file and no state file`() {
        val session = session()
        session.begin()
        loop.advanceBy(1500)

        session.leave()
        loop.advanceBy(10_000)
        assertEquals(RunnerView.Idle, view)
        assertTrue(written.isEmpty())
        assertFalse(stateFile.written())
    }

    @Test
    fun `can't be left once it runs, only finished`() {
        val session = session()
        session.begin()
        loop.advanceBy(3000)

        assertFalse(session.leave())
        assertTrue(view is RunnerView.Running)
        assertEquals(1, loop.scheduled)
    }

    @Test
    fun `a leave sent as the count-in ends still leaves, though its block runs after the last tick`() {
        // #318: back pressed right at the end of the count-in queued its block behind the last tick, which
        // started the session while the route had already handed back to RN.
        val session = session()
        session.begin()
        loop.advanceBy(2999)
        loop.hold()

        assertTrue(session.leave())
        loop.advanceBy(1)
        loop.flushHeld()
        loop.advanceBy(10_000)
        assertEquals(RunnerView.Idle, view)
        assertTrue(written.isEmpty())
        assertFalse(stateFile.written())
    }

    @Test
    fun `stays left when the leave lands before the count-in began`() {
        val session = session()
        session.leave()
        session.begin()
        loop.advanceBy(10_000)

        assertEquals(RunnerView.Idle, view)
        assertTrue(written.isEmpty())
    }

    @Test
    fun `ends a step whose end wake was lost, on the next thing that happens`() {
        // Seen on the S25+ (#306): an end wake never ran and the session sat on 0:00. With every timer
        // lost and the step long past its end, a pause and resume reschedules, and that wakes at once.
        val session = session(planOf(ROW)).apply { begin() }
        loop.advanceBy(3000)
        loop.dropPending()
        loop.now += 70_000

        session.send(RunnerCommand.TogglePause)
        session.send(RunnerCommand.TogglePause)
        loop.advanceBy(0)

        assertTrue("still ${views.last()}", view is RunnerView.Completed)
    }

    @Test
    fun `completes by itself when the workout's last step is a countdown that ends`() {
        // Seen on the S25+ (#306): the last HIIT round of Foundations · Push sat at 0:00 for good.
        session(planOf(BURPEES)).begin()
        loop.advanceBy(3000)
        // Work, rest, work: 40 + 20 + 40 seconds, and a little over.
        loop.advanceBy(100_500)
        assertTrue("still ${views.last()}", view is RunnerView.Completed)
    }

    @Test
    fun `ends a hold on time by itself, sleeping until its moments rather than polling`() {
        session().begin()
        loop.advanceBy(3000)
        assertEquals(1, loop.scheduled)

        loop.advanceBy(24_999)
        assertTrue(step is RunnerStep.Hold)
        loop.advanceBy(1)
        assertTrue(step is RunnerStep.Rest)
        // The minimum crossed at 15 s, the ticks at 22, 23 and 24, then the hand-over to the rest.
        assertEquals(listOf(RunnerCue.MILESTONE, RunnerCue.TICK, RunnerCue.TICK, RunnerCue.TICK), cues.drop(4).take(4))
    }

    @Test
    fun `shows the screen nothing new for a cue alone`() {
        session().begin()
        loop.advanceBy(3000)
        val before = views.size
        loop.advanceBy(15_000) // the milestone

        assertEquals(before, views.size)
    }

    @Test
    fun `tells the screen what Undo would take back, and when an edit that moves nothing clears it`() {
        val circuit =
            WorkoutBlock.Circuit(
                rounds = 2,
                restBetweenExercisesSec = null,
                restBetweenRoundsSec = null,
                members = listOf(CircuitMember("pullups"), CircuitMember("plank")),
            )
        val workout = Workout("w", "W", listOf(circuit))
        val session = session(RunnerPlan.Runnable(workout, RUNNER_EXERCISES, buildSteps(workout, RUNNER_EXERCISES)))
        session.begin()
        loop.advanceBy(3000)
        session.send(RunnerCommand.Advance((view as RunnerView.Running).snapshot.visit))
        val inRound = LoggedUnit.Set(1, PreviousSet.Reps(6, 20.0), circuitExercise = "Pull-ups")
        assertEquals(inRound, (view as RunnerView.Running).logged)

        // A circuit member's sets are refused: the snapshot stays the same object, only the record goes.
        session.send(RunnerCommand.AddSet((view as RunnerView.Running).snapshot.visit))
        assertEquals(null, (view as RunnerView.Running).logged)
    }

    @Test
    fun `stops the timer while paused and picks it up on resume`() {
        val session = session()
        session.begin()
        loop.advanceBy(3000)
        session.send(RunnerCommand.TogglePause)
        assertEquals(0, loop.scheduled)

        loop.advanceBy(60_000)
        session.send(RunnerCommand.TogglePause)
        loop.advanceBy(25_000)
        assertTrue(step is RunnerStep.Rest)
    }

    @Test
    fun `ignores commands sent during the count-in`() {
        val session = session()
        session.begin()
        session.send(RunnerCommand.Finish(visit = 0))
        loop.advanceBy(3000)

        assertTrue(view is RunnerView.Running)
    }

    @Test
    fun `completes on Finish, with the backup pending, and sleeps no more`() {
        val session = session()
        session.begin()
        loop.advanceBy(3000)
        session.send(RunnerCommand.Finish((view as RunnerView.Running).snapshot.visit))

        val completed = view as RunnerView.Completed
        assertEquals(FinishBackupState.PENDING, completed.backup)
        assertTrue(completed.session.endedAt != null)
        assertEquals(1, backups)
        assertEquals(0, loop.scheduled)
        assertFalse(stateFile.written())

        session.backedUp(failed = true)
        assertEquals(FinishBackupState.FAILED, (view as RunnerView.Completed).backup)
    }

    @Test
    fun `keeps time through an effect that throws`() {
        failCues = true
        session().begin()
        loop.advanceBy(3000 + 25_000)

        assertTrue(step is RunnerStep.Rest)
        assertEquals(1, loop.scheduled)
    }

    @Test
    fun `leaves a count-in that throws, with nothing written, rather than crash`() {
        session().begin()
        loop.advanceBy(1000)
        failClock = true
        loop.advanceBy(1000)

        assertEquals(RunnerView.Idle, view)
        assertTrue(written.isEmpty())
        assertEquals(0, loop.scheduled)
    }

    /** The host stopped the loop with its timers for [ms], as an iPhone does its app's, and it runs again (#776). */
    private fun RunnerSession.away(ms: Long) {
        loop.dropPending()
        loop.now += ms
        catchUp()
    }

    @Test
    fun `told the time after its loop stopped, goes on from where the clock is`() {
        val session = session(planOf(PULLUPS))
        session.begin()
        loop.advanceBy(3000)
        session.send(RunnerCommand.Advance((view as RunnerView.Running).snapshot.visit))
        assertTrue(step is RunnerStep.Rest)

        session.away(ms = 60_000)
        assertTrue(step is RunnerStep.Rest)
        assertEquals(1, loop.scheduled)
        session.away(ms = 60_000)
        assertTrue(step is RunnerStep.Reps)
        val logged = written.last().entries.single() as SessionEntry.Reps
        assertEquals(90.0, logged.sets.first().restTakenSec, 0.0)
    }

    @Test
    fun `a count-in its loop stopped under starts the session on the way back`() {
        val session = session()
        session.begin()
        loop.advanceBy(1000)
        session.away(ms = 60_000)
        assertEquals(isoInstant(loop.now), (view as RunnerView.Running).session.startedAt)
    }

    @Test
    fun `told the time once finished, shows nothing again`() {
        val session = session()
        session.begin()
        loop.advanceBy(3000)
        session.send(RunnerCommand.Finish((view as RunnerView.Running).snapshot.visit))
        session.backedUp(null)
        val shown = views.size
        session.away(ms = 60_000)
        assertEquals(shown, views.size)
    }

    @Test
    fun `left on a rest past the limit, ends on the way back at the rest's end`() {
        val session = session(planOf(PULLUPS))
        session.begin()
        loop.advanceBy(3000)
        session.send(RunnerCommand.Advance((view as RunnerView.Running).snapshot.visit))
        val restEnds = loop.now + 90_000
        var ahead: AwaySchedule? = null
        session.setRunnerVisible(false)
        session.leftAlone { ahead = it }
        cues.clear()

        // The rest's own timer comes due, and the screen says it shows again, before the host's word.
        loop.advanceBy(idleLimitMsOf(idleMinutes) + 90_000)
        session.setRunnerVisible(true)
        loop.advanceBy(0)
        session.catchUp()
        assertEquals(restEnds + idleLimitMsOf(idleMinutes), ahead?.idleEndsAt)
        assertTrue(view is RunnerView.Completed)
        assertEquals(isoInstant(restEnds), written.last().endedAt)
        assertEquals(1, backups)
        assertTrue(cues.isEmpty())
        assertFalse(stateFile.written())
    }

    @Test
    fun `left short of the limit, goes on`() {
        val session = session(planOf(PULLUPS))
        session.begin()
        loop.advanceBy(3000)
        session.setRunnerVisible(false)
        session.leftAlone {}
        session.away(ms = idleLimitMsOf(idleMinutes) - 1)
        assertTrue(step is RunnerStep.Reps)
    }

    @Test
    fun `nothing is ahead of a count-in or a finished session`() {
        val session = session(planOf(ROW))
        var said = 0
        session.begin()
        session.setRunnerVisible(false)
        session.leftAlone { said++ }
        loop.advanceBy(3000)
        session.send(RunnerCommand.Finish((view as RunnerView.Running).snapshot.visit))
        session.leftAlone { said++ }
        assertEquals(0, said)
    }

    /** The launch's Resume (#307): [plan]'s session, as the service left it at T0, rebuilt [awayMs] later. */
    private fun resumed(
        plan: RunnerPlan.Runnable,
        awayMs: Long,
    ): RunnerSession {
        val dead = startRunner(plan, null, T0).state
        stateFile.save(dead.snapshot, debounce = false)
        loop.advanceBy(awayMs)
        val session = session(plan)
        session.begin(resumeRunner(RunnerRecovery.Prompt(dead.snapshot, dead.session), loop.now))
        loop.advanceBy(0)
        return session
    }

    @Test
    fun `resumes a rebuilt session paused, with no count-in, its state file rewritten`() {
        resumed(planOf(PLANK, PULLUPS), awayMs = 5_000)

        val running = view as RunnerView.Running
        assertTrue(running.snapshot.clock.paused)
        assertTrue(views.none { it is RunnerView.CountingIn })
        assertTrue(cues.isEmpty())
        val saved = decodeRunnerSnapshot(File(runnerStateFileFor(stateFile.dir, running.snapshot.sessionId)).readText())
        assertEquals(running.snapshot, (saved as SnapshotRead.Read).snapshot)

        loop.advanceBy(600_000) // paused: nothing ends by itself
        assertEquals(running.snapshot.stepIndex, (view as RunnerView.Running).snapshot.stepIndex)
    }

    @Test
    fun `completes a resumed session whose last step ran out during the kill`() {
        resumed(planOf(ROW), awayMs = 600_000)

        assertTrue(view is RunnerView.Completed)
        assertEquals(1, backups)
        assertFalse(stateFile.written())
    }

    /** The program editor moved this session's slot (#461): the runner records the new pair. */
    @Test
    fun `moves a running session with its slot, writing it`() {
        val session = session(start = slot(2, null))
        session.begin()
        loop.advanceBy(3000)

        session.reslot(Reslot("p", mapOf(Slot(2, null) to Slot(1, "A"))))
        loop.advanceBy(0)

        assertEquals(1L to "A", written.last().let { it.programWeek to it.programDay })
        assertEquals(1L, (view as RunnerView.Running).session.programWeek)
    }

    /** A Save during the count-in: the session it starts records the new pair, or none for a removed slot. */
    @Test
    fun `holds a move sent during the count-in for the session it starts`() {
        val session = session(start = slot(2, null))
        session.begin()
        loop.advanceBy(1500)

        session.reslot(Reslot("p", mapOf(Slot(2, null) to null)))
        loop.advanceBy(1500)

        assertEquals("p", written.last().program)
        assertEquals(null, written.last().programWeek)
    }

    /**
     * A Save after the session finished (#461 review): the completion screen, Done already tapped or a
     * backup's warning on it, must not be shown again with the backup back at PENDING (the #317 shape).
     */
    @Test
    fun `leaves a finished session's completion alone when a program is saved`() {
        val session = session(planOf(ROW))
        session.begin()
        loop.advanceBy(3000)
        session.send(RunnerCommand.Finish((view as RunnerView.Running).snapshot.visit))
        loop.advanceBy(0)
        session.backedUp(failed = true)
        loop.advanceBy(0)
        val shown = views.size

        session.reslot(Reslot("q", emptyMap()))
        session.reslot(Reslot("p", mapOf(Slot(2, null) to Slot(1, null))))
        loop.advanceBy(0)

        assertEquals(shown, views.size)
        assertEquals(FinishBackupState.FAILED, (view as RunnerView.Completed).backup)
    }

    /**
     * A load picked on the phone and logged from the session card adopts as one logged on the phone does.
     * The card's Log set never passed the screen, which held the pick, so it used to adopt nothing.
     */
    @Test
    fun `adopts a picked load whose set is logged from the session card`() {
        val session = session(planOf(PULLUPS))
        session.begin()
        loop.advanceBy(3000)
        val running = view as RunnerView.Running
        session.send(RunnerCommand.PickLoad(25.0, 8, running.snapshot.visit))
        assertEquals(emptyList<Pair<String, Double>>(), adopted)

        val aim = SessionAim(running.snapshot.sessionId, running.snapshot.visit)
        assertTrue(session.tap(SessionTap(aim, SessionControl.Advance)))
        assertEquals(listOf("pullups" to 25.0), adopted)
    }

    // A forgotten session (#723). The engine's rules for which steps wait on the user are `:shared`'s
    // RunnerIdleTest; these are about the clock the session keeps for it.

    /** Sends what a card's button asks of the session on screen; whether it went. The button's URI is `:app`'s. */
    private fun RunnerSession.tap(tap: SessionTap): Boolean =
        tap.command((view as RunnerView.Running).snapshot.sessionId)?.let(::send) != null

    /** A pull-ups session counted in and on its first set, which waits on the user. */
    private fun waiting(): RunnerSession =
        session(planOf(PULLUPS)).also {
            it.setRunnerVisible(true)
            it.begin()
            loop.advanceBy(3000)
        }

    @Test
    fun `ends a session waiting on the user once the runner has been hidden for the limit`() {
        val session = waiting()
        val lastActivity = (view as RunnerView.Running).snapshot.updatedAt
        loop.advanceBy(5 * MINUTE)
        session.setRunnerVisible(false)
        loop.advanceBy(30 * MINUTE - 1)
        assertTrue(view is RunnerView.Running)

        loop.advanceBy(1)
        val completed = view as RunnerView.Completed
        assertEquals(isoInstant(lastActivity), completed.session.endedAt)
        assertEquals(1, backups)
        assertFalse(stateFile.written())
        assertEquals(0, loop.scheduled)
    }

    @Test
    fun `never ends one while the runner is on screen`() {
        waiting()
        loop.advanceBy(5 * 60 * MINUTE)

        assertTrue(view is RunnerView.Running)
        assertEquals(0, loop.scheduled)
    }

    @Test
    fun `coming back cancels the clock, and leaving again starts it over`() {
        val session = waiting()
        session.setRunnerVisible(false)
        loop.advanceBy(20 * MINUTE)
        session.setRunnerVisible(true)
        assertEquals(0, loop.scheduled)
        loop.advanceBy(60 * MINUTE)
        assertTrue(view is RunnerView.Running)

        session.setRunnerVisible(false)
        loop.advanceBy(30 * MINUTE - 1)
        assertTrue(view is RunnerView.Running)
        loop.advanceBy(1)
        assertTrue(view is RunnerView.Completed)
    }

    @Test
    fun `a second report of hidden doesn't restart the clock`() {
        val session = waiting()
        session.setRunnerVisible(false)
        loop.advanceBy(20 * MINUTE)
        session.setRunnerVisible(false)
        loop.advanceBy(10 * MINUTE)

        assertTrue(view is RunnerView.Completed)
    }

    @Test
    fun `a tap on the session card counts as activity, even one that changes nothing`() {
        val session = waiting()
        session.setRunnerVisible(false)
        loop.advanceBy(20 * MINUTE)
        // Back on the first set, with nothing to take back: the engine leaves the state as it was.
        session.send(RunnerCommand.Prev((view as RunnerView.Running).snapshot.visit))
        loop.advanceBy(29 * MINUTE)
        assertTrue(view is RunnerView.Running)

        val running = view as RunnerView.Running
        val aim = SessionAim(running.snapshot.sessionId, running.snapshot.visit)
        assertTrue(session.tap(SessionTap(aim, SessionControl.Advance)))
        // The tap logged the first set. Its rest runs its own clock, and the next set's clock starts as
        // the rest ends by itself, 90 seconds on.
        loop.advanceBy(REST + 30 * MINUTE - 1)
        assertTrue(step is RunnerStep.Reps)
        loop.advanceBy(1)
        assertTrue(view is RunnerView.Completed)
    }

    @Test
    fun `leaves a step running its own clock alone, however long the runner is hidden`() {
        val session = session(planOf(WALK))
        session.setRunnerVisible(true)
        session.begin()
        loop.advanceBy(3000)
        session.setRunnerVisible(false)
        loop.advanceBy(5 * 60 * MINUTE)

        assertTrue(view is RunnerView.Running)
    }

    @Test
    fun `ends a step paused off screen, at the moment it was paused`() {
        val session = session(planOf(WALK))
        session.setRunnerVisible(true)
        session.begin()
        loop.advanceBy(3000)
        session.setRunnerVisible(false)
        loop.advanceBy(10 * MINUTE)
        session.send(RunnerCommand.TogglePause)
        val paused = (view as RunnerView.Running).snapshot.updatedAt
        loop.advanceBy(30 * MINUTE)

        assertEquals(isoInstant(paused), (view as RunnerView.Completed).session.endedAt)
    }

    @Test
    fun `never ends one with the setting Off`() {
        idleMinutes = 0
        val session = waiting()
        session.setRunnerVisible(false)
        loop.advanceBy(5 * 60 * MINUTE)

        assertTrue(view is RunnerView.Running)
        assertEquals(0, loop.scheduled)
    }

    @Test
    fun `reads the limit as it stands, so a change in Settings applies to the session running`() {
        val session = waiting()
        idleMinutes = 15
        session.setRunnerVisible(false)
        loop.advanceBy(15 * MINUTE)

        assertTrue(view is RunnerView.Completed)
    }

    // Settings changed while the runner is hidden (#725's review): the timer already set reads it again.
    @Test
    fun `holds Off chosen while hidden, against the timer already set`() {
        val session = waiting()
        session.setRunnerVisible(false)
        loop.advanceBy(10 * MINUTE)
        idleMinutes = 0
        loop.advanceBy(5 * 60 * MINUTE)

        assertTrue(view is RunnerView.Running)
        assertEquals(0, loop.scheduled)
    }

    @Test
    fun `waits out a longer limit chosen while hidden`() {
        val session = waiting()
        session.setRunnerVisible(false)
        loop.advanceBy(10 * MINUTE)
        idleMinutes = 60
        loop.advanceBy(50 * MINUTE - 1)
        assertTrue(view is RunnerView.Running)

        loop.advanceBy(1)
        assertTrue(view is RunnerView.Completed)
    }

    @Test
    fun `starts the clock when Settings turns it on while hidden`() {
        idleMinutes = 0
        val session = waiting()
        session.setRunnerVisible(false)
        loop.advanceBy(10 * MINUTE)
        idleMinutes = 15
        session.limitChanged()
        loop.advanceBy(5 * MINUTE - 1)
        assertTrue(view is RunnerView.Running)

        loop.advanceBy(1)
        assertTrue(view is RunnerView.Completed)
    }

    @Test
    fun `leaves the session open when the limit can't be read`() {
        val session = waiting()
        failLimit = true
        session.setRunnerVisible(false)
        loop.advanceBy(5 * 60 * MINUTE)

        assertTrue(view is RunnerView.Running)
    }

    private fun slot(
        week: Long,
        day: String?,
    ) = RunnerStart.Planned(SessionParams.ProgramSlot("p", week, day))
}

private const val MINUTE = 60_000L
private const val REST = 90_000L // PULLUPS' rest
