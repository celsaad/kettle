// `AtomicReference`: the JVM's own there, and the one common form that keeps its ordering.
@file:OptIn(ExperimentalAtomicApi::class)

package com.casco.kettle.shell.runner

import com.casco.kettle.domain.AwaySchedule
import com.casco.kettle.domain.CountIn
import com.casco.kettle.domain.LoggedUnit
import com.casco.kettle.domain.Reslot
import com.casco.kettle.domain.RunnerCommand
import com.casco.kettle.domain.RunnerContext
import com.casco.kettle.domain.RunnerPlan
import com.casco.kettle.domain.RunnerStart
import com.casco.kettle.domain.RunnerState
import com.casco.kettle.domain.RunnerTransition
import com.casco.kettle.domain.awaySchedule
import com.casco.kettle.domain.endedWhileAway
import com.casco.kettle.domain.idleEndAt
import com.casco.kettle.domain.lastLogged
import com.casco.kettle.domain.nextTimeUpdateAt
import com.casco.kettle.domain.reduceRunner
import com.casco.kettle.domain.reslotRunner
import com.casco.kettle.domain.startRunner
import com.casco.kettle.domain.updateCountIn
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/**
 * One session as its host runs it, Android's service being one (#305): the count-in it owns (#297),
 * then #304's engine, fed every command and timer firing on [loop]'s one thread, with its effects
 * carried out there too.
 *
 * - [now] is wall-clock time read through the host's anchor on a clock nothing sets, so a clock
 *   change mid-session moves nothing (`ClockAnchor`).
 * - The timer isn't a 1 Hz poll: it sleeps until the engine's next moment ([nextTimeUpdateAt]), which
 *   lands on the step's own second boundaries, so it can't drift from the floor RN ticked on.
 * - [publish] gets a new view only when the snapshot or the session changed, not for a cue alone.
 * - Off screen, a step waiting on the user ends the session once [idleLimitMs] have passed with
 *   nothing happening (#723): the same one timer sleeps until [idleEndAt], which a step's own wake and
 *   an idle deadline never both have. Coming back cancels it, and a command from the session card or
 *   the watch counts as activity, restarting it. The limit is read again as the timer fires and when
 *   Settings or the debug build's session-check changes it ([limitChanged], #744), so Off, chosen while
 *   hidden, holds.
 * - A command that throws is logged and the last good state kept (#297).
 *
 * Everything a caller calls posts to the loop, so state is only ever read and written there.
 */
@Suppress(
    "LongParameterList", // Each is the host's to hand over; a holder would serve its one call site.
    "TooManyFunctions", // One entry point per thing the host and the shell hand it, each posting to the loop.
)
class RunnerSession(
    private val plan: RunnerPlan.Runnable,
    private val start: RunnerStart?,
    private val loop: RunnerLoop,
    private val now: () -> Long,
    private val effects: RunnerEffects,
    private val publish: (RunnerView) -> Unit,
    /** The log, the units and the program's loads the sets open from, read once as the session opens. */
    private val context: RunnerContext = RunnerContext(),
    /** The limit for a forgotten session in ms, 0 for Off, asked each time a deadline is worked out. */
    private val idleLimitMs: () -> Long,
) {
    /** Where the session's effects log their failures, the session logs its own. */
    private val log = effects.log

    private var countIn: CountIn? = null
    private var state: RunnerState? = null
    private var timer: Cancellable? = null
    private var shown: RunnerView? = null

    /**
     * When the runner last left the screen, or null while it's showing; until the screen first says,
     * taken as showing, since it is the visible runner that starts a session. A command sent while
     * hidden can only be a session card's or the watch's, and moves it to the time of the tap.
     */
    private var hiddenSince: Long? = null

    /**
     * [hiddenSince] while [leftAlone], until [catchUp]. Nothing else moves the session meanwhile: a timer that
     * came due as the loop stood still, or the screen saying it's showing again, would run first on the way back
     * and pass for something happening, and a forgotten session would go on.
     */
    private var leftSince: Long? = null

    /** Slot moves sent during the count-in, for the session it starts ([reslot]). */
    private val heldReslots = mutableListOf<Reslot>()

    /**
     * Whether it was left or started, decided once. Set off the loop by [leave], on the caller's thread,
     * so a leave sent as the count-in ends wins against the last tick even though its block is queued
     * behind it (#318); a late [begin] can't undo a leave either.
     */
    private val phase = AtomicReference(Phase.OPEN)

    /**
     * Counts in, or with [rebuilt], picks up a session the process died under (#307): `resumeRunner`'s,
     * already caught up and paused, so there's no count-in, and its effects (a rest that ran out, or the
     * whole session ending during the kill) are carried out as any transition's are.
     */
    fun begin(rebuilt: RunnerTransition? = null) =
        loop.post {
            if (phase.load() == Phase.LEFT) return@post
            if (rebuilt == null) {
                countIn = CountIn(now())
                countInStep()
                return@post
            }
            if (state != null || countIn != null || !phase.compareAndSet(Phase.OPEN, Phase.STARTED)) return@post
            try {
                settle(rebuilt)
            } catch (
                @Suppress("TooGenericExceptionCaught") e: Exception,
            ) {
                log.warn(TAG, "Couldn't resume the session", e)
            }
        }

    fun send(command: RunnerCommand) =
        loop.post {
            if (hiddenSince != null) hiddenSince = now()
            apply(command)
        }

    /**
     * The program editor's slot moves (#461), applied to the session once it has one: during the
     * count-in there is no session yet, and the one [start] makes would record the old pair, so the
     * moves are held and applied as it starts. A known gap, named rather than closed: one posted after
     * the host adopts this session but before [begin] has started the count-in finds neither a state
     * nor a count-in, and is dropped, so that session records the old pair.
     */
    fun reslot(reslot: Reslot) =
        loop.post {
            val current = state
            try {
                when {
                    current == null -> {
                        if (countIn != null) heldReslots += reslot
                    }

                    // A finished session is the completion screen's: settling it again would show it
                    // again with its backup back at PENDING, over Home after a Done (#317's shape).
                    current.finished -> {}

                    else -> {
                        reslotRunner(current, reslot).takeIf { it.state !== current }?.let(::settle)
                    }
                }
            } catch (
                @Suppress("TooGenericExceptionCaught") e: Exception,
            ) {
                // Never thrown out, as a command's isn't (#297): the session keeps its old pair.
                log.warn(TAG, "Moving the session with its slot failed; it keeps its old pair", e)
            }
        }

    /**
     * Leaves during the count-in, which has written nothing, so nothing is left behind (#297). Once
     * the session runs it can only be finished, and this does nothing. Whether it left, answered at
     * once: false when the count-in had already ended, and the session is running.
     */
    fun leave(): Boolean {
        if (phase.compareAndSet(Phase.OPEN, Phase.LEFT)) {
            loop.post {
                timer?.cancel()
                countIn = null
                show(RunnerView.Idle)
            }
        }
        return phase.load() == Phase.LEFT
    }

    /** What the runner's screen reports (#306): alerts only while it isn't showing, a flush as it goes. */
    fun setRunnerVisible(visible: Boolean) {
        // Read here: a loop held up as the app leaves runs this only on the way back (#777).
        val at = now()
        loop.post {
            effects.alerts.runnerVisible = visible
            if (!visible) effects.flushState()
            // Only a change of visibility restarts the idle clock: a second report of hidden isn't activity.
            if (visible == (hiddenSince != null)) {
                hiddenSince = if (visible) null else at
                state?.takeIf { !it.finished }?.let(::reschedule)
            }
        }
    }

    /**
     * The app is off the screen and this loop about to stop, until [catchUp]: [said] is told what is ahead of the
     * session (#777).
     */
    fun leftAlone(said: (AwaySchedule) -> Unit) =
        loop.post {
            val hidden = hiddenSince ?: return@post
            val current = state?.takeIf { !it.finished } ?: return@post
            leftSince = hidden
            timer?.cancel()
            try {
                said(awaySchedule(current, hidden, idleLimit()))
            } catch (
                @Suppress("TooGenericExceptionCaught") e: Exception,
            ) {
                log.warn(TAG, "Couldn't work out what is ahead; there will be no alerts", e)
            }
        }

    /**
     * The host stopped this loop while the app was away, and it runs again (#776): the engine is told the time
     * at once, since a timer set before the phone slept may not have counted the sleep. A count-in left
     * part way goes on to its start, which is now, and a session left past its limit ends as it would have (#777).
     */
    fun catchUp() =
        loop.post {
            val current = state
            val left = leftSince
            leftSince = null
            when {
                current == null -> {
                    timer?.cancel()
                    countInStep()
                }

                // Settled again, a finished session would show its completion over the Home Done went to.
                !current.finished -> {
                    val ended = left != null && endForgotten(current, left)
                    if (!ended) apply(RunnerCommand.TimeUpdate(current.snapshot.visit))
                }
            }
        }

    /** Settings wrote a new idle limit: the deadline is worked out again from it, or dropped for Off. */
    fun limitChanged() =
        loop.post {
            try {
                state?.takeIf { !it.finished }?.let(::reschedule)
            } catch (
                @Suppress("TooGenericExceptionCaught") e: Exception,
            ) {
                log.warn(TAG, "Couldn't reschedule for the new idle limit", e)
            }
        }

    /** The finish backup's answer: null where none is set up, else whether it failed. */
    fun backedUp(failed: Boolean?) =
        loop.post {
            val completed = shown as? RunnerView.Completed ?: return@post
            val outcome =
                when (failed) {
                    null -> FinishBackupState.NONE
                    true -> FinishBackupState.FAILED
                    false -> FinishBackupState.OK
                }
            show(completed.copy(backup = outcome))
        }

    private fun endForgotten(
        current: RunnerState,
        left: Long,
    ): Boolean =
        try {
            endedWhileAway(current, left, idleLimit(), now(), context)?.also(::settle) != null
        } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
            log.warn(TAG, "Couldn't end the forgotten session; it goes on", e)
            false
        }

    private fun countInStep() {
        // Not after a leave whose own block is still queued: no tick for a count-in already left.
        val counting = countIn?.takeIf { phase.load() != Phase.LEFT } ?: return
        try {
            val at = now()
            val update = updateCountIn(counting, at)
            // A leave already sent wins, start cue and all; its own block, queued behind this one, shows Idle.
            if (update.done && !phase.compareAndSet(Phase.OPEN, Phase.STARTED)) return
            update.cues.forEach(effects::cue)
            if (update.done) {
                countIn = null
                settle(startRunner(plan, start, at, context))
            } else {
                countIn = update.countIn
                show(RunnerView.CountingIn(plan, start, update.countIn))
                val next = counting.startedAt + (update.countIn.elapsedSeconds(at) + 1) * MS_PER_SECOND
                timer = loop.postDelayed(next - at, ::countInStep)
            }
        } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
            // Nothing has been written unless the session started, so leaving costs nothing; a session
            // that did start keeps the state settle() left it in.
            log.warn(TAG, "The count-in failed", e)
            if (state == null) {
                // Ended as a leave does, so a leave after this one still says it left.
                phase.store(Phase.LEFT)
                countIn = null
                show(RunnerView.Idle)
            }
        }
    }

    /**
     * A command or a timer firing, which never throws out (#297). A failed transition leaves the last
     * good state; one that fails after it has settled keeps the new state, perhaps with no timer, so a
     * step that ends by itself then waits for the user's tap instead.
     */
    private fun apply(command: RunnerCommand) {
        val current = state ?: return
        try {
            settle(reduceRunner(current, command, now(), context))
        } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
            log.warn(TAG, "A runner command failed; the last good state stands", e)
        }
    }

    /**
     * The idle timer, firing: the limit and [hiddenSince] read again, since Settings may have changed
     * the one and a card's tap moved the other while the runner was hidden (a tap whose command threw
     * included, which [apply] doesn't reschedule for: an overdue step's failing update would spin). A
     * deadline still ahead, or none now, is scheduled again rather than ended on.
     */
    private fun idleWake(visit: Long) {
        val current = state?.takeIf { !it.finished } ?: return
        val hidden = hiddenSince ?: return
        val limit = idleLimit()
        val deadline = idleEndAt(current.snapshot, hidden, limit)
        if (deadline != null && now() >= deadline) {
            apply(RunnerCommand.EndIdle(visit, hidden, limit))
        } else {
            reschedule(current)
        }
    }

    private fun settle(settled: RunnerTransition) {
        // The first transition with a session takes the moves held through the count-in ([reslot]).
        val transition =
            heldReslots.fold(settled) { last, held ->
                reslotRunner(last.state, held).let { RunnerTransition(it.state, last.effects + it.effects) }
            }
        heldReslots.clear()
        val after = transition.state
        state = after
        effects.carryOut(transition.effects, after.snapshot)
        if (after.finished) {
            timer?.cancel()
            show(RunnerView.Completed(plan, after.session, FinishBackupState.PENDING))
            return
        }
        val logged = lastLogged(after)
        if ((shown as? RunnerView.Running)?.shows(after, logged) != true) {
            show(RunnerView.Running(plan, after.snapshot, after.session, start, logged, context))
        }
        reschedule(after)
    }

    private fun reschedule(after: RunnerState) {
        timer?.cancel()
        timer = null
        if (leftSince != null) return
        val at = now()
        val (wake, fire) = nextWake(after, at) ?: return
        timer = loop.postDelayed(maxOf(0, wake - at), fire)
    }

    /**
     * The step's own next moment, or else, off screen, the idle deadline, with what to do then. The idle
     * end is checked again as it fires ([idleWake]), and by the engine against the state it lands on.
     */
    private fun nextWake(
        after: RunnerState,
        at: Long,
    ): Pair<Long, () -> Unit>? {
        val visit = after.snapshot.visit
        val wake = nextTimeUpdateAt(after.snapshot, at)
        val hidden = hiddenSince
        return when {
            wake != null -> wake to { apply(RunnerCommand.TimeUpdate(visit)) }
            hidden == null -> null
            else -> idleEndAt(after.snapshot, hidden, idleLimit())?.let { it to { idleWake(visit) } }
        }
    }

    /**
     * Settings' limit, or Off where reading it throws: a session left open beats one ended on a guess. A
     * file that's missing or refused reads as the default, which the host supplies.
     */
    private fun idleLimit(): Long =
        runCatching(idleLimitMs)
            .onFailure { log.warn(TAG, "Couldn't read the idle limit; leaving the session open", it) }
            .getOrDefault(0L)

    private fun show(view: RunnerView) {
        shown = view
        publish(view)
    }
}

private enum class Phase { OPEN, LEFT, STARTED }

/** Whole seconds into the count-in at [now]. */
private fun CountIn.elapsedSeconds(now: Long): Long = (now - startedAt) / MS_PER_SECOND

private const val TAG = "RunnerSession"

/**
 * Whether this view already shows [state]. The undo record is compared as well: it can clear with
 * neither the snapshot nor the session changing, on an edit that changes nothing.
 */
private fun RunnerView.Running.shows(
    state: RunnerState,
    logged: LoggedUnit?,
) = snapshot === state.snapshot && session === state.session && this.logged == logged
