package com.casco.kettle.shell.describe

import androidx.compose.runtime.Composable
import com.casco.kettle.domain.PlanSummary
import com.casco.kettle.ui.i18n.pluralText
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.today_exercises
import com.casco.kettle.ui.res.today_exercisesAndSets
import com.casco.kettle.ui.res.today_exercises_zero
import com.casco.kettle.ui.res.today_sets
import com.casco.kettle.ui.res.today_sets_zero
import org.jetbrains.compose.resources.stringResource

/**
 * "3 exercises, 12 sets", or "3 exercises" when the work isn't all sets; null with no exercises. Today's
 * card and Workout preview's header (#439) both say it, so a workout counts the same on each.
 */
@Composable
internal fun contentsText(summary: PlanSummary): String? {
    val exercises =
        summary.exercises.size.takeIf { it > 0 }?.let {
            pluralText(Res.plurals.today_exercises, Res.string.today_exercises_zero, it)
        } ?: return null
    return summary.sets?.let { sets ->
        stringResource(
            Res.string.today_exercisesAndSets,
            exercises,
            pluralText(Res.plurals.today_sets, Res.string.today_sets_zero, sets),
        )
    } ?: exercises
}
