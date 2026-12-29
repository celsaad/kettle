package com.casco.kettle.shell.runner

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.casco.kettle.domain.RunnerStep
import com.casco.kettle.shell.i18n.formatClock
import com.casco.kettle.shell.i18n.strings
import com.casco.kettle.ui.i18n.pluralText
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.session_amrap_roundDone
import com.casco.kettle.ui.res.session_forTime_roundsOf
import com.casco.kettle.ui.res.session_forTime_roundsOf_zero
import com.casco.kettle.ui.res.session_forTime_stopped
import com.casco.kettle.ui.res.session_interval_repsIntoRound
import com.casco.kettle.ui.res.session_logged_round
import com.casco.kettle.ui.res.session_undo
import org.jetbrains.compose.resources.stringResource

/**
 * A for time (#649): AMRAP's screen with the clock counting up and the rounds counted against the target,
 * "2 of 3 rounds". The last round's tap holds the clock at that second on this same screen: Done logs
 * the time it held, however late it's pressed, and Undo takes the round back and races on, the clock
 * having run underneath. A cap counts down beneath the time with AMRAP's bar and ends the run unfinished;
 * its extra reps come in the cap's last minute, as on AMRAP. No Skip: the last round, the cap or End.
 */
@Composable
internal fun ForTimeScreen(
    step: RunnerStep.Interval,
    context: StepContext,
) {
    val strings = strings()
    val inputs = context.snapshot.inputs
    val rounds = inputs.roundsCompleted
    val target = step.targetRounds ?: 1
    val held = inputs.finishedAtSec
    val capped = !step.countUp
    StepLayout(
        top = {
            StepHeader(strings.stepLabel(step, inputs), step.exerciseName, strings.circuitSpoken(step))
            StepNotes(step.notes)
        },
        middle = {
            PausedLine(context.paused)
            if (held != null) {
                // Drawn still, and said so: a clock that stopped ticking reads as frozen to the eye only.
                val time = formatClock(held.toDouble())
                val stopped = stringResource(Res.string.session_forTime_stopped, time)
                Numeral(time, CLOCK_NUMERAL, Modifier.semantics { stateDescription = stopped })
            } else {
                Numeral(formatClock(context.elapsed.toDouble()), CLOCK_NUMERAL, color = clockInk(context.paused))
                if (capped) FillBar(context.spent, fill = barFill(context.paused))
            }
            val count =
                pluralText(
                    Res.plurals.session_forTime_roundsOf,
                    Res.string.session_forTime_roundsOf_zero,
                    target.toInt(),
                    "$rounds",
                )
            PaceLine(count, lastTimeText(context))
        },
        under = {
            IntervalLoad(context)
            if (held == null && capped && context.remaining <= LAST_MINUTE_SEC) {
                Stepper(
                    stringResource(Res.string.session_interval_repsIntoRound, "${rounds + 1}"),
                    inputs.extraReps,
                    context,
                    onSet = context::setExtraReps,
                )
            }
        },
        controls = {
            if (held == null && rounds > 0) {
                LoggedPanel(stringResource(Res.string.session_logged_round, "$rounds")) {
                    context.setRounds(rounds - 1)
                }
            }
        },
        bottom = { ForTimeRow(context, held != null, rounds, target) },
    )
}

/** Held, Done logs the time and Undo races on; racing, "Round N done" with Pause to the side. */
@Composable
private fun ForTimeRow(
    context: StepContext,
    held: Boolean,
    rounds: Long,
    target: Long,
) {
    if (held) {
        val undo = RowAction(stringResource(Res.string.session_undo), null, { context.setRounds(target - 1) })
        BottomRow(doneAction(context), back = { context.prev() }, side = undo)
    } else {
        // AMRAP's, sized for two digits and keeping the round in the main slot while paused (#566, #521).
        val round = rounds + 1
        val twoDigits = ROUND_DIGITS.map { stringResource(Res.string.session_amrap_roundDone, "$it$it") }
        val label = stringResource(Res.string.session_amrap_roundDone, "$round")
        val roundDone = RowAction(label, null, { context.setRounds(round) }, listOf(label) + twoDigits)
        BottomRow(roundDone, back = { context.prev() }, side = pauseAction(context))
    }
}
