package com.casco.kettle.domain

import kotlin.math.max
import kotlin.math.min

// A for time's finish in the engine (#649): the last round holds the clock, and taking it back thaws it.

/**
 * A for time's rounds held to its target, and its finish (#649): the last round freezes the clock at
 * that second, the clock's own end set to none so neither the cap nor a catch-up ends the step under
 * it; taking that round back thaws it, the cap back, and the time since counted, the clock having run
 * on underneath. Done then logs the frozen second, however late it is pressed.
 */
internal fun forTimeEdited(
    state: RunnerState,
    step: RunnerStep.Interval,
    edited: StepInputs,
    now: Long,
): RunnerTransition {
    val snapshot = state.snapshot
    val target = step.targetRounds ?: 1
    val rounds = min(edited.roundsCompleted, target)
    val frozen = snapshot.inputs.finishedAtSec
    val inputs =
        when {
            rounds == target && frozen == null -> {
                edited.copy(roundsCompleted = rounds, extraReps = 0, finishedAtSec = elapsedSec(snapshot.clock, now))
            }

            rounds < target -> {
                edited.copy(roundsCompleted = rounds, finishedAtSec = null)
            }

            else -> {
                // Frozen: no unfinished round to hold extra reps.
                edited.copy(roundsCompleted = rounds, extraReps = 0)
            }
        }
    if (inputs == snapshot.inputs) return unchanged(state)
    // Thawed past the cap, the run ends now rather than back at the cap, so what follows isn't backdated
    // (the logged time is held to the cap all the same).
    val cap = stepEndSec(step)
    val endSec =
        when {
            inputs.finishedAtSec != null -> 0.0
            step.endsBy(cap) -> max(cap, elapsedSec(snapshot.clock, now).toDouble())
            else -> cap
        }
    val clock = snapshot.clock.copy(stepEndSec = endSec)
    return RunnerTransition(state.copy(snapshot = snapshot.copy(inputs = inputs, clock = clock)), emptyList())
}

/**
 * Whether this interval ends by itself at [endSec], its clock's end: a count-up never does, and a for
 * time frozen at its finish has its clock's end set to 0, which no countdown's target ever is (#649).
 */
internal fun RunnerStep.Interval.endsBy(endSec: Double): Boolean = !countUp && endSec > 0.0

/**
 * From a held finish, the card's Undo is the round before the last (#655), which takes the finish back;
 * null anywhere else, where a stale "Round N done" must not count down.
 */
internal fun StepInputs.heldUndone(rounds: Long): StepInputs? =
    copy(roundsCompleted = rounds).takeIf { finishedAtSec != null && rounds == roundsCompleted - 1 }
