package com.casco.kettle.shell.runner

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.casco.kettle.domain.SessionEntry
import com.casco.kettle.domain.sessionEntryResult
import com.casco.kettle.shell.R
import com.casco.kettle.shell.history.entryResultText
import com.casco.kettle.shell.theme.Spacing

/**
 * Last time as it was logged (#650): an AMRAP's rounds and load, "last time 7 · 16 kg"; a for time's
 * result as History words it, "last time 9:42 · 9 kg", or its rounds with the unfinished marker.
 */
@Composable
internal fun lastTimeText(context: StepContext): String? {
    val resources = LocalResources.current
    return when (val last = context.readings.lastRun) {
        is SessionEntry.Amrap -> {
            last.weightKg?.takeIf { it > 0 }?.let {
                stringResource(
                    R.string.session_amrap_lastTimeLoaded,
                    "${last.roundsCompleted}",
                    resources.weightText(it, context.units),
                )
            } ?: stringResource(R.string.session_amrap_lastTime, "${last.roundsCompleted}")
        }

        is SessionEntry.ForTime -> {
            stringResource(
                R.string.session_forTime_lastTime,
                resources.entryResultText(sessionEntryResult(last), context.units),
            )
        }

        else -> {
            null
        }
    }
}

/**
 * An AMRAP's or a for time's load (#672): the reps screen's control, shown when the step opened with a
 * load, from its target or last time. Decided once a visit, so − down to 0 doesn't take it away under the
 * finger.
 */
@Composable
internal fun IntervalLoad(context: StepContext) {
    val shown = remember(context.snapshot.visit) { context.snapshot.inputs.weightKg > 0 }
    if (shown) {
        Box(Modifier.padding(top = Spacing.three)) { LoadControl(context) }
    }
}
