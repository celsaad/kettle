// `AtomicReference`: the JVM's own there, and the one common form that keeps its ordering.
@file:OptIn(ExperimentalAtomicApi::class)

package com.casco.kettle.shell.runner

import com.casco.kettle.domain.RunnerCommand
import com.casco.kettle.domain.Session
import com.casco.kettle.shell.files.Stamped
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.concurrent.Volatile
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.time.Clock

/**
 * The running session, for the life of the process (#297): what the runner's screen observes and
 * sends commands to, whatever shows it, since what hosts the session (Android's `RunnerService`)
 * outlives any screen. One session at a time: a runner opened while one runs attaches to it and its
 * start is ignored.
 */
object RunnerHost {
    private val views = MutableStateFlow<RunnerView>(RunnerView.Idle)

    /** Changes only on transitions (#295). */
    val view: StateFlow<RunnerView> = views.asStateFlow()

    /**
     * The session and the start before it, as one value moved in one step ([move]), since the main thread
     * and the runner's both move it: a leave sees the start on its way or the session it became, never
     * neither.
     */
    private val held = AtomicReference(Held(null, PendingStart.NONE))

    /** The host's, while it runs one. Set only by [adopt], cleared only by [release]. */
    val session: RunnerSession? get() = held.load().session

    @Volatile private var runnerVisible = false

    /**
     * A forgotten session's limit in ms, over Settings' minutes, while set: only a debug build
     * sets it, Android's RunnerCommandReceiver or the iPhone app's `-idleSeconds`, for the session checks'
     * check of the idle end (#744), so that check takes seconds rather than a real 15 minutes. Held in
     * memory, so a process death clears it. Null in a release build, where nothing sets it.
     */
    @Volatile var idleLimitOverrideMs: Long? = null

    /**
     * The host wrote the running session, on the main thread, handed over as written so native
     * screens show it without reading the log again (#324): Home's next-up and History follow (#297).
     * The current screens', like `LibraryAdopt.onLibraryWritten`.
     */
    var onSessionWritten: ((Stamped<Session>) -> Unit)? = null

    val active: RunnerView.Active? get() = views.value as? RunnerView.Active

    /**
     * The session the host is running and still writing, if one: the program editor moves it with a
     * `Reslot` handed to [session], not by writing its file, which the next set would write back over
     * (#461).
     */
    val runningSessionId: String? get() = (views.value as? RunnerView.Running)?.session?.id

    /**
     * Has [send] ask the runner's host for a session, unless one runs, which the caller attaches to
     * instead, or a start is already on its way, whoever asked for it (#318), or the launch's prompt is
     * still unanswered (#307). A [send] that throws is a start that came to nothing.
     */
    fun open(send: () -> Unit) {
        held.move {
            if (it.pending != PendingStart.NONE || active != null || LaunchRecovery.state.value != null) return
            it.copy(pending = PendingStart.SENT)
        }
        runCatching(send).onFailure { startEnded() }.getOrThrow()
    }

    fun send(command: RunnerCommand) {
        session?.send(command)
    }

    /**
     * Leaves during the count-in, which stops the host with nothing written; nothing once it runs.
     * A leave before the host has a session is held for it (#318).
     */
    fun leave(): Leave {
        val before =
            held.move {
                if (it.pending == PendingStart.SENT) it.copy(pending = PendingStart.LEFT) else it
            }
        if (before.pending == PendingStart.SENT || before.pending == PendingStart.LEFT) return Leave.GONE
        return if (before.session?.leave() != false) Leave.GONE else Leave.RUNNING
    }

    /** What the runner's screen reports as it comes and goes (#306), held for a session started after. */
    fun setRunnerVisible(visible: Boolean) {
        runnerVisible = visible
        session?.setRunnerVisible(visible)
    }

    /** The completion screen's Done: the session is behind us. */
    fun dismiss() {
        views.update { if (it is RunnerView.Completed) RunnerView.Idle else it }
    }

    val visible: Boolean get() = runnerVisible

    /**
     * The host's new session, made the one the screen talks to and the start it answers over; a
     * leave held for it is applied now. False, adopting nothing, while one is already held: checked
     * on the runner's thread, which is the only one that adopts, so two starts can't begin two (#318).
     */
    fun adopt(created: RunnerSession): Boolean {
        val before =
            held.move {
                if (it.session != null || active != null) return false
                // Still starting until it first shows: a resume, which [open] didn't send, has none.
                val starting = it.pending != PendingStart.NONE
                Held(created, if (starting) PendingStart.ADOPTED else PendingStart.NONE)
            }
        if (before.pending == PendingStart.LEFT) created.leave()
        return true
    }

    /** [owned] is over with its host: no longer the session, unless a newer one already is. */
    fun release(owned: RunnerSession?) {
        held.move { if (it.session === owned) it.copy(session = null) else it }
    }

    /** The start [open] sent came to nothing (no plan, or Android refused the foreground) or the host is gone. */
    fun startEnded() {
        held.move { it.copy(pending = PendingStart.NONE) }
    }

    /**
     * What [owner]'s session publishes, while it's still the session, with an Idle also calling [stop]:
     * a leave before the count-in has shown anything publishes Idle over Idle, which Android's service,
     * collecting the views, never sees, so without this it stayed up behind Home with nothing to run.
     */
    fun publisher(
        owner: () -> RunnerSession?,
        stop: () -> Unit,
    ): (RunnerView) -> Unit =
        { view ->
            if (session === owner()) {
                // Its first view, whatever it is, is the start answered: [active] or Idle say the rest.
                held.move { if (it.pending == PendingStart.ADOPTED) it.copy(pending = PendingStart.NONE) else it }
                publish(view)
                if (view == RunnerView.Idle) stop()
            }
        }

    /**
     * The host's clock: wall-clock time anchored on one that a correction of the system's can't move
     * (`ClockAnchor`; Android's is `elapsedRealtime()`), which the screen draws its seconds from too: on
     * the plain wall clock, a network time correction mid-session showed a rest at 0:00 for as long as
     * the correction before it ended, or ended it with time still showing. The wall clock while no host
     * runs, when there's nothing timed to draw.
     */
    @Volatile var now: () -> Long = ::wallClock

    /**
     * A completion only ever follows a session that's active or already complete, so one arriving while
     * the host is Idle is stale: the finish backup's answer, republishing the completion with its
     * outcome after Done dismissed it. Kept, it put the old completion back, and the next runner opened
     * on that rather than on its own start (#317's review; the likely cause of a Done that stuck). Only
     * that answer, which carries an outcome: a completion still pending can follow Idle, when a resume
     * after process death finds the last step ran out during the kill (#307).
     */
    fun publish(view: RunnerView) {
        // In one step: this runs on the runner's thread and dismiss() on the main one, and a separate read
        // and write let a Done land between them and the stale completion back in.
        views.update { if (view.isBackupAnswer() && it == RunnerView.Idle) it else view }
    }
}

/** The clock [RunnerHost.now] reads while no session is hosted. */
fun wallClock(): Long = Clock.System.now().toEpochMilliseconds()

/** The session [RunnerHost] holds, and the start on its way to being one. */
private data class Held(
    val session: RunnerSession?,
    /**
     * From [RunnerHost.open] sending the start until the session it made first shows, or the host gives up
     * (#318): the ~100 ms, up to the sounds' timeout, when nothing the screen can see says a session is
     * coming, so [RunnerHost.active] can't be what refuses a second start.
     */
    val pending: PendingStart,
)

/**
 * Moves this to what [next] makes of it, in one step, and returns what it was before. Run again where
 * another thread moved it meanwhile, so [next] reads and does nothing else.
 */
private inline fun AtomicReference<Held>.move(next: (Held) -> Held): Held {
    while (true) {
        val before = load()
        if (compareAndSet(before, next(before))) return before
    }
}

/** Where [RunnerHost.open]'s start is before its session shows (#318). */
private enum class PendingStart {
    NONE,

    /** Sent to the host, which has no session for it yet. */
    SENT,

    /** Sent, then left before the host had a session: [RunnerHost.adopt] leaves the one it's given. */
    LEFT,

    /** The host's session, which a leave now goes to, hasn't shown anything yet. */
    ADOPTED,
}

/** The finish backup's republished completion, the one kind that can only ever follow the session. */
private fun RunnerView.isBackupAnswer() = this is RunnerView.Completed && backup != FinishBackupState.PENDING
