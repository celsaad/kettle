package com.casco.kettle.shell.home

import androidx.compose.runtime.Composable
import com.casco.kettle.domain.ExerciseType
import com.casco.kettle.domain.WorkoutShape
import com.casco.kettle.ui.i18n.pluralText
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.format_block
import com.casco.kettle.ui.res.format_block_zero
import com.casco.kettle.ui.res.format_listSeparator
import com.casco.kettle.ui.res.format_restOnly
import com.casco.kettle.ui.res.format_type_amrap
import com.casco.kettle.ui.res.format_type_cardio
import com.casco.kettle.ui.res.format_type_emom
import com.casco.kettle.ui.res.format_type_for_time
import com.casco.kettle.ui.res.format_type_hiit
import com.casco.kettle.ui.res.format_type_loaded_distance
import com.casco.kettle.ui.res.format_type_reps
import com.casco.kettle.ui.res.format_type_rest
import com.casco.kettle.ui.res.format_type_timed_hold
import com.casco.kettle.ui.res.format_workoutShape
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * A workout's one-line summary, "5 blocks · reps, hold" (#484): the types listed
 * plainly, with no "mixed" in front, and no duration (#412). Today's rows, Library's Workouts and the
 * preview read it.
 */
@Composable
fun workoutShapeText(shape: WorkoutShape): String {
    val labels = shape.types.map { stringResource(typeLabel(it)) }
    val separator = stringResource(Res.string.format_listSeparator)
    val types = if (labels.isEmpty()) stringResource(Res.string.format_restOnly) else labels.joinToString(separator)
    val blocks = pluralText(Res.plurals.format_block, Res.string.format_block_zero, shape.blockCount)
    return stringResource(Res.string.format_workoutShape, blocks, types)
}

private fun typeLabel(type: ExerciseType): StringResource =
    when (type) {
        ExerciseType.Hiit -> Res.string.format_type_hiit
        ExerciseType.Emom -> Res.string.format_type_emom
        ExerciseType.Amrap -> Res.string.format_type_amrap
        ExerciseType.ForTime -> Res.string.format_type_for_time
        ExerciseType.Reps -> Res.string.format_type_reps
        ExerciseType.TimedHold -> Res.string.format_type_timed_hold
        ExerciseType.LoadedDistance -> Res.string.format_type_loaded_distance
        ExerciseType.Cardio -> Res.string.format_type_cardio
        ExerciseType.Rest -> Res.string.format_type_rest
    }
