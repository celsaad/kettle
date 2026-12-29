package com.casco.kettle.shell.runner

import com.casco.kettle.domain.IntervalVariant
import com.casco.kettle.domain.RunnerStep
import com.casco.kettle.domain.StepInputs
import com.casco.kettle.domain.isMinute
import com.casco.kettle.domain.jsNumber
import com.casco.kettle.shell.i18n.Strings
import com.casco.kettle.shell.timeline.circuitWord
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.format_metres
import com.casco.kettle.ui.res.session_circuit_accessibility
import com.casco.kettle.ui.res.session_header_amrap
import com.casco.kettle.ui.res.session_header_cardio
import com.casco.kettle.ui.res.session_header_circuit
import com.casco.kettle.ui.res.session_header_emomInterval
import com.casco.kettle.ui.res.session_header_emomMinute
import com.casco.kettle.ui.res.session_header_forTime
import com.casco.kettle.ui.res.session_header_forTimeFinished
import com.casco.kettle.ui.res.session_header_hold
import com.casco.kettle.ui.res.session_header_loadedDistance
import com.casco.kettle.ui.res.session_header_reps
import com.casco.kettle.ui.res.session_header_rest
import com.casco.kettle.ui.res.session_header_work
import org.jetbrains.compose.resources.StringResource

// The step header's label line (#409), and what a reader hears for it inside a circuit.

/**
 * The header's label line (#409): the step's kind and where it sits, "Reps · set 1 of 4". Inside a
 * circuit it is the circuit's round instead, which is the count a member's own sets give way to there.
 * An AMRAP's is the round under way, which only its [inputs] know (#417); a for time's counts it against
 * the target, or says the run is finished once the last round has stopped the clock (#649).
 */
fun Strings.stepLabel(
    step: RunnerStep,
    inputs: StepInputs,
): String {
    // A rest says so even inside a circuit; its spoken line (circuitSpoken) still gives the round.
    val circuit = step.circuit?.takeIf { step !is RunnerStep.Rest }
    // Placeholders by name, alphabetically: circuit, index, total.
    if (circuit != null) {
        return getString(
            Res.string.session_header_circuit,
            circuitWord(circuit.name),
            "${circuit.round}",
            "${circuit.rounds}",
        )
    }
    return when (step) {
        is RunnerStep.Reps -> {
            getString(Res.string.session_header_reps, "${step.setIndex}", "${step.setTotal}")
        }

        is RunnerStep.Hold -> {
            getString(Res.string.session_header_hold, "${step.setIndex}", "${step.setTotal}")
        }

        is RunnerStep.LoadedDistance -> {
            val distance = getString(Res.string.format_metres, jsNumber(step.distanceMeters))
            getString(Res.string.session_header_loadedDistance, distance, "${step.setIndex}", "${step.setTotal}")
        }

        is RunnerStep.Rest -> {
            getString(Res.string.session_header_rest)
        }

        is RunnerStep.Interval -> {
            intervalLabel(step, inputs)
        }
    }
}

private fun Strings.intervalLabel(
    step: RunnerStep.Interval,
    inputs: StepInputs,
): String {
    val index = "${step.setIndex}"
    val total = "${step.setTotal}"
    val round = inputs.roundsCompleted + 1
    return when (step.variant) {
        IntervalVariant.HIIT -> getString(Res.string.session_header_work, index, total)
        IntervalVariant.EMOM -> getString(emomLabel(step), index, total)
        IntervalVariant.AMRAP -> getString(Res.string.session_header_amrap, "$round")
        IntervalVariant.FOR_TIME -> forTimeLabel(step, inputs, round)
        IntervalVariant.CARDIO -> getString(Res.string.session_header_cardio)
    }
}

private fun Strings.forTimeLabel(
    step: RunnerStep.Interval,
    inputs: StepInputs,
    round: Long,
): String {
    if (inputs.finishedAtSec != null) return getString(Res.string.session_header_forTimeFinished)
    val target = step.targetRounds ?: 1
    return getString(Res.string.session_header_forTime, "${minOf(round, target)}", "$target")
}

/** "Minute" only where an interval is one; a 40-second EMOM counts intervals. */
private fun emomLabel(step: RunnerStep.Interval): StringResource =
    if (step.isMinute) {
        Res.string.session_header_emomMinute
    } else {
        Res.string.session_header_emomInterval
    }

/**
 * What a reader hears for the label line inside a circuit: the round, and which member of it this is,
 * which the line itself leaves out. Null outside one, where the line says it all, and on a rest: a rest
 * carries the position of the work it follows, and a description replaces the words it describes, so a
 * reader would hear the finished member's position and never "Rest".
 */
fun Strings.circuitSpoken(step: RunnerStep): String? =
    step.circuit?.takeIf { step !is RunnerStep.Rest }?.let {
        // Placeholders by name, alphabetically: circuit, index, member, memberTotal, total.
        getString(
            Res.string.session_circuit_accessibility,
            circuitWord(it.name),
            "${it.round}",
            "${it.member}",
            "${it.memberTotal}",
            "${it.rounds}",
        )
    }
