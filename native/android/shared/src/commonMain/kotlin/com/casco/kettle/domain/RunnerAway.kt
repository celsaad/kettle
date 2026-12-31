package com.casco.kettle.domain

// A session whose host can't run while the app is away (#777, iOS): what will happen to it with nobody
// touching it, worked out as it is left, and what did, worked out on the way back or at the next launch.

/** A step that ends by itself [at] a moment ahead, handing over to [next], with [after] the snapshot then. */
data class AwayEnd(
    val at: Long,
    val ended: RunnerStep,
    val next: RunnerStep?,
    val after: RunnerSnapshot,
)

/** What is ahead of a session left at [leftAt]: each step [ends], then, if it comes to that, the session's own end. */
data class AwaySchedule(
    val sessionId: String,
    val leftAt: Long,
    val ends: List<AwayEnd>,
    /** When the user's limit ends it as forgotten (#723), or null when it won't. */
    val idleEndsAt: Long?,
)

/** The schedule for [state], left at [leftAt] with a forgotten session's limit at [limitMs], 0 for Off. */
fun awaySchedule(
    state: RunnerState,
    leftAt: Long,
    limitMs: Long,
): AwaySchedule {
    val snapshot = state.snapshot
    val times = upcomingStepEnds(snapshot)
    val ends =
        times.mapIndexed { crossed, at ->
            val index = snapshot.stepIndex + crossed
            AwayEnd(
                at,
                snapshot.steps[index],
                snapshot.steps.getOrNull(index + 1),
                snapshot.copy(stepIndex = index + 1),
            )
        }
    val landed = times.lastOrNull()?.let { caughtUp(state, it, RunnerContext()).state } ?: state
    val idleEndsAt = if (landed.finished) null else idleEndAt(landed.snapshot, leftAt, limitMs)
    return AwaySchedule(snapshot.sessionId, leftAt, ends, idleEndsAt)
}

/**
 * [state], left at [leftAt], ended as forgotten if [limitMs] had passed by [now], or null when it hadn't. The
 * steps that ran out first commit at their own ends, and the last of those is the last activity, which the
 * session is saved as ended at, as it is where the host runs on. Nobody was there for a cue or an alert.
 */
fun endedWhileAway(
    state: RunnerState,
    leftAt: Long,
    limitMs: Long,
    now: Long,
    context: RunnerContext = RunnerContext(),
): RunnerTransition? {
    val last = upcomingStepEnds(state.snapshot).lastOrNull { it <= now }
    val caught = last?.let { caughtUp(state, it, context) } ?: unchanged(state)
    val visit = caught.state.snapshot.visit
    val ended = reduceRunner(caught.state, RunnerCommand.EndIdle(visit, leftAt, limitMs), now, context)
    // A workout that ran out by itself wasn't forgotten: the catch-up says so.
    if (caught.state.finished || !ended.state.finished) return null
    return ended
}

private fun caughtUp(
    state: RunnerState,
    at: Long,
    context: RunnerContext,
): RunnerTransition = reduceRunner(state, RunnerCommand.TimeUpdate(state.snapshot.visit), at, context)
