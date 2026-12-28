package com.casco.kettle.shell.runner

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import com.casco.kettle.domain.PreviousSet
import com.casco.kettle.domain.RunnerStep
import com.casco.kettle.shell.i18n.formatClock
import com.casco.kettle.shell.theme.Spacing

/**
 * A loaded-distance set (#675): a max-effort hold's screen, counting up from the moment it opens with no
 * Go tap, and the reps screen's load control, which Done logs as it reads. No cues and no bar: there is
 * no target time. End leaves a set in progress out of the log, which the engine decides.
 */
@Composable
internal fun LoadedDistanceScreen(
    step: RunnerStep.LoadedDistance,
    context: StepContext,
) {
    val resources = LocalResources.current
    val readings = context.readings
    StepLayout(
        top = {
            StepHeader(
                resources.stepLabel(step, context.snapshot.inputs),
                step.exerciseName,
                resources.circuitSpoken(step),
            )
            // In a short room the load comes straight after the name (#730), as the reps step's does (#721):
            // at 200% text the two-line step label, the name and Sets and Swap filled the scroll on their own,
            // so ahead of the clock wasn't high enough.
            if (LocalShortStep.current) LoadControl(context)
            ActionRow(context)
            StepNotes(step.notes)
            PreviousRow(
                (readings.previous as? PreviousSet.LoadedDistance)?.let {
                    resources.previousSetText(it, context.units, step.distanceMeters)
                },
                readings.beatsBest,
            )
        },
        middle = {
            PausedLine(context.paused)
            Numeral(formatClock(context.elapsed.toDouble()), CLOCK_NUMERAL, color = clockInk(context.paused))
        },
        under = { if (!LocalShortStep.current) Box(Modifier.padding(top = Spacing.three)) { LoadControl(context) } },
        bottom = { ClockRow(context, doneAction(context)) },
    )
}
