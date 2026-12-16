package com.casco.kettle.domain

// Doing a stop out of order (#629), as a move rather than a jump: the stop's steps move up to the step
// on screen and everything from there on follows them, so nothing is skipped and "done" still means
// "before the step on screen", which Coming up, the progress count, Advance and Prev all rest on.

/**
 * A stop on Coming up that can be done now: an exercise outside a circuit, named by its member key, or
 * a whole circuit, named by its block. Names rather than positions, since the list it points into is
 * the one being reordered.
 */
sealed interface MoveUpTarget {
    data class Member(
        val memberKey: String,
    ) : MoveUpTarget

    data class Circuit(
        val blockIndex: Int,
    ) : MoveUpTarget
}

/**
 * [target] done now, if Coming up offers it: the sheet's rule is the engine's, so a stop it draws as
 * not tappable is refused here too, leaving the state as it was. Nothing is written: the step on screen
 * goes back unlogged and starts over when it comes round, re-seeded by the identity check in
 * `reduceRunner`.
 *
 * Unlike the other step edits this keeps the undo record. It is cleared there because an edit can move
 * the step the last commit left, but a move touches nothing before the step on screen, where
 * [LastCommit.resultingIndex] points, so Back straight after it still takes back the set just logged.
 */
internal fun moveUp(
    state: RunnerState,
    target: MoveUpTarget,
): RunnerTransition {
    val snapshot = state.snapshot
    val offered = comingUpTimeline(snapshot.steps, snapshot.stepIndex).stops.any { it.moveUp == target }
    if (!offered) return unchanged(state)
    val at = snapshot.stepIndex
    val (picked, displaced) = snapshot.steps.drop(at).partition { target.picks(it) }
    val moved = snapshot.copy(steps = snapshot.steps.take(at) + picked + displaced)
    return RunnerTransition(state.copy(snapshot = moved), listOf(RunnerEffect.PlayCue(RunnerCue.EXERCISE_CHANGE)))
}

private fun MoveUpTarget.picks(step: RunnerStep): Boolean =
    when (this) {
        is MoveUpTarget.Member -> step.circuit == null && step.memberKey == memberKey
        is MoveUpTarget.Circuit -> step.circuit != null && step.blockIndex == blockIndex
    }
