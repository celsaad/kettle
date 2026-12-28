package com.casco.kettle.domain

import kotlin.math.max

// A forgotten session ending by itself (#723): a session left waiting on the user while the runner is
// off screen ends once the user's limit has passed since the last thing that happened, logging what was
// logged and nothing for the step on screen.

/**
 * When a session left at [snapshot] ends by itself, or null when it won't: the runner is on screen
 * ([hiddenSince] null), the setting is Off ([limitMs] 0), or the step on screen isn't waiting on
 * the user. The clock runs from the later of the last activity ([RunnerSnapshot.updatedAt]) and the
 * moment the runner left the screen, so a session forgotten on screen isn't ended the moment it goes.
 *
 * The limit is in milliseconds, though Settings offers whole minutes ([idleLimitMsOf]): a debug build's
 * session-check sets seconds, so its check of this end needn't wait out a real 15 minutes (#744).
 */
fun idleEndAt(
    snapshot: RunnerSnapshot,
    hiddenSince: Long?,
    limitMs: Long,
): Long? {
    if (hiddenSince == null || limitMs <= 0 || !waitingOnUser(snapshot)) return null
    return max(snapshot.updatedAt, hiddenSince) + limitMs
}

/** Settings' limit, in whole minutes with 0 for Off, as [idleEndAt] takes it. */
fun idleLimitMsOf(minutes: Int): Long = minutes.coerceAtLeast(0) * MS_PER_MINUTE

/**
 * Whether nothing will happen on the step on screen until the user acts: a reps set, a parked ad-hoc
 * session, or any step paused. A running clock never counts, though some only the user ends (a max
 * hold, open-ended cardio, a loaded-distance set, a for time waiting for Done): ending one would cut a
 * set in progress short or throw away a result, so it stays open until the user comes back.
 */
private fun waitingOnUser(snapshot: RunnerSnapshot): Boolean =
    when (snapshot.step) {
        null -> snapshot.adhoc
        is RunnerStep.Reps -> true
        else -> snapshot.clock.paused
    }

/** The two ends a command asks for: the user's Finish, and a forgotten session's. */
internal fun ended(
    state: RunnerState,
    command: RunnerCommand,
    now: Long,
): RunnerTransition =
    when (command) {
        is RunnerCommand.EndIdle -> endIdle(state, command, now)
        is RunnerCommand.Finish -> finish(state, aimed = command.visit == state.snapshot.visit, now)
        else -> unchanged(state)
    }

/**
 * [RunnerCommand.EndIdle] applied at [now]: the session ended at its last activity, with nothing
 * committed for the step on screen, if the idle deadline still says so. Checked again here rather than
 * trusted from the timer, so a late or stale one does nothing.
 */
private fun endIdle(
    state: RunnerState,
    command: RunnerCommand.EndIdle,
    now: Long,
): RunnerTransition {
    val snapshot = state.snapshot
    val deadline = idleEndAt(snapshot, command.hiddenSince, command.limitMs)
    if (command.visit != snapshot.visit || deadline == null || now < deadline) return unchanged(state)
    val session = state.session.copy(endedAt = isoInstant(snapshot.updatedAt))
    return RunnerTransition(
        state.copy(session = session, finished = true, lastCommit = null),
        listOf(RunnerEffect.WriteSession(session), RunnerEffect.Completed(session, idle = true)),
    )
}

private const val MS_PER_MINUTE = 60_000L
