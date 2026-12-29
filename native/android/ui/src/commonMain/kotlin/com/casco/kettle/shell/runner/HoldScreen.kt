package com.casco.kettle.shell.runner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import com.casco.kettle.domain.PreviousSet
import com.casco.kettle.domain.RunnerStep
import com.casco.kettle.domain.holdTarget
import com.casco.kettle.shell.i18n.strings
import com.casco.kettle.shell.i18n.timeText
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.session_hold_captionOpen
import com.casco.kettle.ui.res.session_hold_stopsAt
import com.casco.kettle.ui.res.session_hold_target
import com.casco.kettle.ui.res.session_hold_targetOnly
import org.jetbrains.compose.resources.stringResource

/**
 * A hold counts up. Its bar runs to the top of the range, with the range itself a band from the minimum
 * (#417) on a real one, and a max-effort hold, with no scale to draw against, has no bar at all. The
 * line under it says where the hold stops by itself, which is the top of the range.
 */
@Composable
internal fun HoldScreen(
    step: RunnerStep.Hold,
    context: StepContext,
) {
    val strings = strings()
    StepLayout(
        top = {
            StepHeader(
                strings.stepLabel(step, context.snapshot.inputs),
                step.exerciseName,
                strings.circuitSpoken(step),
            )
            ActionRow(context)
            StepNotes(step.notes)
            LastTimeRow(context)
        },
        middle = { HoldClock(step, context.elapsed, context.paused) },
        bottom = { ClockRow(context, doneAction(context)) },
    )
}

/**
 * Last time's hold, the record badge beside it, and, once every hold reached the top last session, the
 * ready-to-progress cue at the end (#732), as the reps set has it in Try's place.
 */
@Composable
private fun LastTimeRow(context: StepContext) {
    val strings = strings()
    val readings = context.readings
    val text = (readings.previous as? PreviousSet.Hold)?.let { strings.previousSetText(it, context.units) }
    if (readings.readyToProgress) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.two)) {
            Box(Modifier.weight(1f)) { PreviousRow(text, readings.beatsBest) }
            ProgressCue(context)
        }
    } else {
        PreviousRow(text, readings.beatsBest)
    }
}

@Composable
private fun HoldClock(
    step: RunnerStep.Hold,
    elapsed: Long,
    paused: Boolean,
) {
    val target = step.holdTargetSec
    PausedLine(paused)
    Row {
        Numeral("$elapsed", HOLD_NUMERAL, Modifier.alignByBaseline(), clockInk(paused))
        Numeral("s", UNIT_NUMERAL, Modifier.alignByBaseline(), runnerColors.textSecondary, leading = null)
    }
    if (target != null) {
        val barSec = step.holdTargetMaxSec?.takeIf { it > target } ?: target
        val bandStart = target.takeIf { barSec > it }?.let { (it / barSec).toFloat() }
        FillBar(if (barSec > 0) (elapsed / barSec).toFloat() else 0f, bandStart, barFill(paused))
    }
    Secondary(holdCaption(step))
}

/**
 * "Target 0:20–0:45 · stops at 0:45" (#462); a single target is where it stops; no target counts up. The
 * counting numeral above stays in seconds: it's a clock running, not a time written down.
 */
@Composable
private fun holdCaption(step: RunnerStep.Hold): String {
    val target = holdTarget(step) ?: return stringResource(Res.string.session_hold_captionOpen)
    val end = step.holdEndSec?.let(::timeText)
    val max = target.maxSec
    return when {
        end == null -> stringResource(Res.string.session_hold_targetOnly, timeText(target.minSec))
        max == null -> stringResource(Res.string.session_hold_stopsAt, end)
        else -> stringResource(Res.string.session_hold_target, end, holdTargetText(target))
    }
}

private val HOLD_NUMERAL = 96.sp
private val UNIT_NUMERAL = 38.sp
