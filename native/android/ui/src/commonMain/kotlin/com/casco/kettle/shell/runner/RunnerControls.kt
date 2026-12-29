package com.casco.kettle.shell.runner

import androidx.compose.runtime.staticCompositionLocalOf
import com.casco.kettle.domain.RunnerCommand
import com.casco.kettle.domain.RunnerRecovery
import com.casco.kettle.domain.RunnerStart
import com.casco.kettle.domain.Session
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * The process's one runner, as its screen observes it and sends to it: whatever owns the engine and the time
 * outlives the screen, so nothing here is the screen's to keep. The app passes its own in
 * ([LocalRunnerControls]).
 */
interface RunnerControls {
    /** Changes only on transitions (#295). */
    val view: StateFlow<RunnerView>

    /**
     * Starts [start], or attaches to the session already running and ignores it. [anyway] is "Start anyway"
     * on a workout too long to run in full.
     */
    fun open(
        start: RunnerStart?,
        anyway: Boolean = false,
    )

    fun send(command: RunnerCommand)

    /** Leaves during the count-in, with nothing written; nothing once the session runs. */
    fun leave(): Leave

    /** The completion screen's Done: the session is behind us. */
    fun dismiss()

    /** What the runner's screen reports as it comes and goes (#306): the step-end alert waits on it. */
    fun setRunnerVisible(visible: Boolean)

    /** The runner's own clock, in wall-clock ms, which the seconds on screen are drawn from. */
    fun now(): Long
}

/** What [RunnerControls.leave] left the screen with. */
enum class Leave {
    /** Nothing runs or will: left, held for the session to come, or there was none. The slot can close. */
    GONE,

    /**
     * The count-in ended first and the session runs (#318): the screen stays to show it, rather than close
     * with a session running unseen.
     */
    RUNNING,
}

/** The app's [RunnerControls]. The runner can't be shown without them. */
val LocalRunnerControls =
    staticCompositionLocalOf<RunnerControls> { error("No RunnerControls: the shell provides them") }

/** What the runner asks of the device it is shown on ([LocalRunnerDevice]). */
interface RunnerDevice {
    /** Whether the screen stays on, until said otherwise. */
    fun keepAwake(awake: Boolean)

    /** One medium tick, for a step the session moved on to ([AdvanceHaptics] says when). */
    fun buzz()

    /** Whether a screen reader is on, now. */
    val screenReaderOn: Boolean

    /** Has the screen reader say [words], which are on no node. */
    fun announce(words: String)
}

/** The app's [RunnerDevice]. The runner can't be shown without it. */
val LocalRunnerDevice = staticCompositionLocalOf<RunnerDevice> { error("No RunnerDevice: the shell provides it") }

/** A session the process died under (#307), and whether its Resume is under way. */
data class InterruptedSession(
    val recovery: RunnerRecovery.Finishable,
    val resuming: Boolean,
)

/** The launch's prompt after process death (#307), as the app holds it ([LocalSessionRecovery]). */
interface SessionRecovery {
    /** The session to ask about now, or null when there's none, which is every launch but one after a kill. */
    val current: InterruptedSession?

    /** [current] as it changes. */
    val changes: Flow<InterruptedSession?>

    /** Has the runner rebuild the session; [current] is resuming until it answers. */
    fun resume()

    /** Waits for the answer to [resume]: whether there is a session to show, running or already over. */
    suspend fun resumed(): Boolean

    /**
     * [write]s [asked]'s session finished, then lets go of it and runs the finish backup (#220). Returns why
     * the disk refused, with the session left to ask about. Does nothing once [asked] isn't the one held: a
     * late tap can't finish the next session, which nobody was asked about. Not cancelled with its caller.
     */
    suspend fun finish(
        asked: RunnerRecovery.Finishable,
        write: suspend (Session) -> Unit,
    ): String?
}

/** The app's [SessionRecovery]. The prompt can't be shown without it. */
val LocalSessionRecovery =
    staticCompositionLocalOf<SessionRecovery> { error("No SessionRecovery: the shell provides it") }
