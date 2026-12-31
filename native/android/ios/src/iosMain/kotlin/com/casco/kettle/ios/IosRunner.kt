package com.casco.kettle.ios

import com.casco.kettle.domain.ClockAnchor
import com.casco.kettle.domain.RunnerCue
import com.casco.kettle.domain.RunnerStart
import com.casco.kettle.shell.files.DiskFiles
import com.casco.kettle.shell.files.LibraryAdopt
import com.casco.kettle.shell.files.StoragePaths
import com.casco.kettle.shell.runner.CueSounds
import com.casco.kettle.shell.runner.FinishBackupState
import com.casco.kettle.shell.runner.HostRunnerControls
import com.casco.kettle.shell.runner.LaunchRecovery
import com.casco.kettle.shell.runner.LaunchSessionRecovery
import com.casco.kettle.shell.runner.LeftAt
import com.casco.kettle.shell.runner.RunnerControls
import com.casco.kettle.shell.runner.RunnerEffects
import com.casco.kettle.shell.runner.RunnerHost
import com.casco.kettle.shell.runner.RunnerOpening
import com.casco.kettle.shell.runner.RunnerSession
import com.casco.kettle.shell.runner.RunnerStateFile
import com.casco.kettle.shell.runner.RunnerView
import com.casco.kettle.shell.runner.SessionRecovery
import com.casco.kettle.shell.runner.StepAlerts
import com.casco.kettle.shell.runner.alerts
import com.casco.kettle.shell.runner.findRunnerRecovery
import com.casco.kettle.shell.runner.idleLimitMs
import com.casco.kettle.shell.runner.resumeOpening
import com.casco.kettle.shell.runner.startOpening
import com.casco.kettle.shell.runner.wallClock
import com.casco.kettle.storage.writeSessionFile
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager
import platform.Foundation.NSLocale
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.currentLocale
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.posix.CLOCK_MONOTONIC
import platform.posix.clock_gettime_nsec_np

/**
 * The running session's host, `RunnerService`'s counterpart, for as long as the process. iOS gives a workout app
 * no way to run on behind the lock screen (#398), so the engine stops with the app ([left]) and on the way
 * back is told the time and replays what it missed ([returned]). Its clock counts through the phone's sleep.
 * What the user would have been told meanwhile is handed to iOS as the app leaves ([AheadAlerts], #777).
 */
@Suppress("LongParameterList") // The phone's own parts, each a test's to replace.
internal class IosRunner(
    private val paths: StoragePaths,
    private val stateDir: String,
    private val loop: QueueLoop,
    sounds: HostedSounds,
    soundsLoop: QueueLoop,
    private val alerts: AheadAlerts,
    private val monotonicMs: () -> Long = ::sleepInclusiveMs,
) {
    private val cues = CuesApart(sounds, soundsLoop, monotonicMs)

    /** On the loop only: from leaving until the session has caught up, when what it passed makes no sound. */
    private var silent = false

    private val heard =
        object : CueSounds {
            override fun on() = cues.on()

            override fun play(cue: RunnerCue) = if (silent) logCue(cue, "away") else cues.play(cue)
        }

    private val leftAt = LeftAt(stateDir, SystemLog)

    /** The launch's prompt over what an ended process left (#307), whose Resume is this host's. */
    val recovery: SessionRecovery =
        LaunchSessionRecovery(stateDir, paths.sessions, SystemLog, rebuild = ::resume, backUp = {})

    val controls: RunnerControls = HostRunnerControls(::open)

    /**
     * At launch, before any screen can start a session: one the process died under is asked about, or ended if it
     * was forgotten. Its Resume reads the library, which the launch has long prepared by the time anyone answers.
     */
    fun recoverAtLaunch() {
        keepOutOfBackups(stateDir)
        LaunchRecovery.recoverAtLaunch(
            stateDir,
            paths.sessions,
            SystemLog,
            ended = { leftAt.endForgotten(it, paths.idleLimit(), wallClock(), paths.sessions) },
            clearAfterDeath = alerts::clear,
        )
    }

    /**
     * The app is off the screen, and iOS may freeze or end it from here: the state file is written, and the
     * engine stops. Not on a mere loss of focus: Control Center and a permission's question leave the runner in
     * view, still counting (#399).
     */
    fun left() {
        // The screen says so too, but maybe after this, and then only once the loop runs again.
        RunnerHost.setRunnerVisible(false)
        RunnerHost.session?.leftAlone {
            leftAt.keep(it.sessionId, it.leftAt)
            alerts.schedule(it.alerts(ALERT_ROOM), RunnerHost.now())
        }
        loop.post { silent = true }
        loop.stop()
    }

    fun returned() {
        loop.start()
        // First, so none is shown over the session it tells of.
        alerts.clear()
        RunnerHost.session?.catchUp()
        loop.post {
            // Again, for a loop too busy to stop in time: it has only now scheduled what leaving asked for.
            alerts.clear()
            // Not with nothing running: the launch's prompt is still over a session that was left.
            if (RunnerHost.session != null) leftAt.clear()
            if (RunnerHost.session != null) cues.activate()
            silent = false
        }
    }

    private fun open(
        start: RunnerStart?,
        anyway: Boolean,
    ) = RunnerHost.open {
        loop.post {
            host(refused = RunnerHost::startEnded) {
                DiskFiles(paths).startOpening(start, anyway, NSLocale.currentLocale, SystemLog)
            }
        }
    }

    private fun resume() =
        loop.post {
            host(refused = { LaunchRecovery.resumeFailed(recoveryNow()) }) { now ->
                DiskFiles(paths).resumeOpening(now, NSLocale.currentLocale, SystemLog)
            }
        }

    /** On the loop: [open]'s session made the one [RunnerHost] runs, then counted into, or picked up. */
    private fun host(
        refused: () -> Unit,
        open: (now: Long) -> RunnerOpening?,
    ) {
        val anchor = ClockAnchor(wallClock(), monotonicMs())
        val now = { anchor.wallAt(monotonicMs()) }
        val opening =
            runCatching { open(now()) }
                .onFailure { SystemLog.warn("Couldn't resolve the session: $it") }
                .getOrNull()
        val created = opening?.let { sessionOf(it, now) }
        if (created == null || !RunnerHost.adopt(created)) return refused()
        RunnerHost.now = now
        leftAt.clear()
        created.setRunnerVisible(RunnerHost.visible)
        cues.load()
        created.begin(opening.rebuilt)
        if (opening.rebuilt == null) return
        // Next on the loop, once the rebuild has settled. One that threw shows nothing, and the prompt comes back.
        loop.post {
            if (RunnerHost.view.value == RunnerView.Idle) {
                release(created)
                LaunchRecovery.resumeFailed(recoveryNow())
            } else {
                LaunchRecovery.answered()
            }
        }
    }

    private fun sessionOf(
        opening: RunnerOpening,
        now: () -> Long,
    ): RunnerSession {
        var current: RunnerSession? = null
        val shown = RunnerHost.publisher({ current }) { release(current) }
        return RunnerSession(
            opening.plan,
            opening.start,
            loop,
            now,
            effects { current },
            publish = {
                shown(it)
                // Its last word, as the service's is, which stops there.
                if (it is RunnerView.Completed && it.backup != FinishBackupState.PENDING) release(current)
            },
            context = opening.context,
            idleLimitMs = paths::idleLimit,
        ).also { current = it }
    }

    private fun effects(owner: () -> RunnerSession?) =
        RunnerEffects(
            writeSession = { writeSessionFile(paths.sessions, it) },
            onSessionWritten = { written ->
                dispatch_async(dispatch_get_main_queue()) { RunnerHost.onSessionWritten?.invoke(written) }
            },
            stateFile = RunnerStateFile(stateDir, loop, SystemLog),
            sounds = heard,
            // Scheduled as the app leaves, and only ever due while it is away, so there is nothing to post live.
            alerts = StepAlerts(post = {}, cancel = alerts::clear, postIdleEnd = {}),
            // No folder backup here yet (#764), so there is none to answer for.
            backUp = { owner()?.backedUp(null) },
            adopt = { exerciseId, weightKg -> LibraryAdopt.adoptLoad(exerciseId, weightKg, SystemLog) },
            log = SystemLog,
        )

    private fun release(owned: RunnerSession?) {
        RunnerHost.release(owned)
        leftAt.clear()
        RunnerHost.now = ::wallClock
    }

    private fun recoveryNow() = findRunnerRecovery(stateDir, paths.sessions, SystemLog)
}

private fun StoragePaths.idleLimit(): Long =
    idleLimitMs(RunnerHost.idleLimitOverrideMs) { DiskFiles(this).preferences()?.idleEndMinutes }

/** Restored onto another phone, a running session's state would offer to resume a workout nobody is doing. */
@OptIn(ExperimentalForeignApi::class)
private fun keepOutOfBackups(dir: String) {
    NSFileManager.defaultManager.createDirectoryAtPath(dir, true, attributes = null, error = null)
    val kept =
        NSURL
            .fileURLWithPath(dir, isDirectory = true)
            .setResourceValue(true, forKey = NSURLIsExcludedFromBackupKey, error = null)
    if (!kept) SystemLog.warn("Couldn't keep the runner's state out of backups")
}

/** `CLOCK_MONOTONIC`, which on iOS goes on while the phone sleeps, unlike `CLOCK_UPTIME_RAW` (#399's P2). */
@OptIn(ExperimentalForeignApi::class)
private fun sleepInclusiveMs(): Long = (clock_gettime_nsec_np(CLOCK_MONOTONIC.toUInt()) / 1_000_000uL).toLong()
