package com.casco.kettle.shell.home

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.casco.kettle.domain.ExerciseType
import com.casco.kettle.domain.WorkoutShape
import com.casco.kettle.shell.R
import com.casco.kettle.shell.i18n.pluralText

/**
 * A workout's one-line summary, "5 blocks · reps, hold" (#484): the types listed
 * plainly, with no "mixed" in front, and no duration (#412). Today's rows, Library's Workouts and the
 * preview read it.
 */
@Composable
fun workoutShapeText(shape: WorkoutShape): String {
    val labels = shape.types.map { stringResource(typeLabel(it)) }
    val separator = stringResource(R.string.format_listSeparator)
    val types = if (labels.isEmpty()) stringResource(R.string.format_restOnly) else labels.joinToString(separator)
    val blocks = pluralText(R.plurals.format_block, R.string.format_block_zero, shape.blockCount)
    return stringResource(R.string.format_workoutShape, blocks, types)
}

@StringRes
private fun typeLabel(type: ExerciseType): Int =
    when (type) {
        ExerciseType.Hiit -> R.string.format_type_hiit
        ExerciseType.Emom -> R.string.format_type_emom
        ExerciseType.Amrap -> R.string.format_type_amrap
        ExerciseType.ForTime -> R.string.format_type_for_time
        ExerciseType.Reps -> R.string.format_type_reps
        ExerciseType.TimedHold -> R.string.format_type_timed_hold
        ExerciseType.LoadedDistance -> R.string.format_type_loaded_distance
        ExerciseType.Cardio -> R.string.format_type_cardio
        ExerciseType.Rest -> R.string.format_type_rest
    }
