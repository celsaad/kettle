package com.casco.kettle.shell.runner

import android.content.res.Resources
import com.casco.kettle.domain.IntervalVariant
import com.casco.kettle.domain.RunnerStep
import com.casco.kettle.domain.StepInputs
import com.casco.kettle.domain.isMinute
import com.casco.kettle.domain.jsNumber
import com.casco.kettle.shell.R

// The step header's label line (#409), and what a reader hears for it inside a circuit.

/**
 * The header's label line (#409): the step's kind and where it sits, "Reps · set 1 of 4". Inside a
 * circuit it is the circuit's round instead, which is the count a member's own sets give way to there.
 * An AMRAP's is the round under way, which only its [inputs] know (#417); a for time's counts it against
 * the target, or says the run is finished once the last round has stopped the clock (#649).
 */
fun Resources.stepLabel(
    step: RunnerStep,
    inputs: StepInputs,
): String {
    // A rest says so even inside a circuit; its spoken line (circuitSpoken) still gives the round.
    val circuit = step.circuit?.takeIf { step !is RunnerStep.Rest }
    // Placeholders by name, alphabetically: circuit, index, total.
    if (circuit != null) {
        return getString(
            R.string.session_header_circuit,
            circuitWord(circuit.name),
            "${circuit.round}",
            "${circuit.rounds}",
        )
    }
    return when (step) {
        is RunnerStep.Reps -> {
            getString(R.string.session_header_reps, "${step.setIndex}", "${step.setTotal}")
        }

        is RunnerStep.Hold -> {
            getString(R.string.session_header_hold, "${step.setIndex}", "${step.setTotal}")
        }

        is RunnerStep.LoadedDistance -> {
            val distance = getString(R.string.format_metres, jsNumber(step.distanceMeters))
            getString(R.string.session_header_loadedDistance, distance, "${step.setIndex}", "${step.setTotal}")
        }

        is RunnerStep.Rest -> {
            getString(R.string.session_header_rest)
        }

        is RunnerStep.Interval -> {
            intervalLabel(step, inputs)
        }
    }
}

private fun Resources.intervalLabel(
    step: RunnerStep.Interval,
    inputs: StepInputs,
): String {
    val index = "${step.setIndex}"
    val total = "${step.setTotal}"
    val round = inputs.roundsCompleted + 1
    return when (step.variant) {
        IntervalVariant.HIIT -> getString(R.string.session_header_work, index, total)
        IntervalVariant.EMOM -> getString(emomLabel(step), index, total)
        IntervalVariant.AMRAP -> getString(R.string.session_header_amrap, "$round")
        IntervalVariant.FOR_TIME -> forTimeLabel(step, inputs, round)
        IntervalVariant.CARDIO -> getString(R.string.session_header_cardio)
    }
}

private fun Resources.forTimeLabel(
    step: RunnerStep.Interval,
    inputs: StepInputs,
    round: Long,
): String {
    if (inputs.finishedAtSec != null) return getString(R.string.session_header_forTimeFinished)
    val target = step.targetRounds ?: 1
    return getString(R.string.session_header_forTime, "${minOf(round, target)}", "$target")
}

/** "Minute" only where an interval is one; a 40-second EMOM counts intervals. */
private fun emomLabel(step: RunnerStep.Interval): Int =
    if (step.isMinute) {
        R.string.session_header_emomMinute
    } else {
        R.string.session_header_emomInterval
    }

/**
 * What a reader hears for the label line inside a circuit: the round, and which member of it this is,
 * which the line itself leaves out. Null outside one, where the line says it all, and on a rest: a rest
 * carries the position of the work it follows, and a description replaces the words it describes, so a
 * reader would hear the finished member's position and never "Rest".
 */
fun Resources.circuitSpoken(step: RunnerStep): String? =
    step.circuit?.takeIf { step !is RunnerStep.Rest }?.let {
        // Placeholders by name, alphabetically: circuit, index, member, memberTotal, total.
        getString(
            R.string.session_circuit_accessibility,
            circuitWord(it.name),
            "${it.round}",
            "${it.member}",
            "${it.memberTotal}",
            "${it.rounds}",
        )
    }

/**
 * A circuit's own name, verbatim (#699), or the word "Circuit" where it has none or only spaces: what its
 * labels open with. The runner's screens still read R through Resources; the Res twin is
 * `shell/timeline/CircuitWord.kt`'s, and the two merge when the runner moves to Res (#593).
 */
fun Resources.circuitWord(name: String?): String =
    name?.takeIf { it.isNotBlank() } ?: getString(R.string.session_circuit_word)
