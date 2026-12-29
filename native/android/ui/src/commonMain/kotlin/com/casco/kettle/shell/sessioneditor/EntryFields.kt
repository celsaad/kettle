package com.casco.kettle.shell.sessioneditor

import androidx.compose.runtime.Composable
import com.casco.kettle.domain.EntryField
import com.casco.kettle.domain.EntryProblem
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.LocatedProblem
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.domain.exerciseName
import com.casco.kettle.domain.jsNumber
import com.casco.kettle.shell.form.withUnit
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.common_saveFailed
import com.casco.kettle.ui.res.exerciseForm_error_mustBeAtLeast
import com.casco.kettle.ui.res.exerciseForm_error_mustBeAtMost
import com.casco.kettle.ui.res.exerciseForm_error_mustBeNumber
import com.casco.kettle.ui.res.exerciseForm_error_mustBeWhole
import com.casco.kettle.ui.res.exerciseForm_error_required
import com.casco.kettle.ui.res.sessionEditor_error_cardioNeedsOne
import com.casco.kettle.ui.res.sessionEditor_error_finishedNeedsARound
import com.casco.kettle.ui.res.sessionEditor_field_distance
import com.casco.kettle.ui.res.sessionEditor_field_duration
import com.casco.kettle.ui.res.sessionEditor_field_elapsed
import com.casco.kettle.ui.res.sessionEditor_field_extraReps
import com.casco.kettle.ui.res.sessionEditor_field_finished
import com.casco.kettle.ui.res.sessionEditor_field_hold
import com.casco.kettle.ui.res.sessionEditor_field_load
import com.casco.kettle.ui.res.sessionEditor_field_reps
import com.casco.kettle.ui.res.sessionEditor_field_rounds
import com.casco.kettle.ui.res.sessionEditor_field_rpe
import com.casco.kettle.ui.res.sessionEditor_problemIn
import com.casco.kettle.ui.res.sessionEditor_problemInSet
import com.casco.kettle.ui.res.sessionEditor_setField
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// The session editor's fields' words: `ENTRY_FIELDS`' labels and units, and the validation
// messages, which `:shared` returns as descriptors (`EntryProblem`) for the screen to put into words.

/** The field's name with its unit, as RN wrote it: "Load (kg)". */
@Composable
internal fun fieldLabel(
    field: EntryField,
    units: UnitSystem,
): String = withUnit(stringResource(field.label), field.unit, units)

/** A per-set field's name: "Set 2 · Reps". */
@Composable
internal fun setFieldName(
    setLabel: String,
    label: String,
): String = stringResource(Res.string.sessionEditor_setField, label, setLabel)

@Composable
internal fun problemText(problem: EntryProblem): String =
    when (problem) {
        is EntryProblem.Required -> {
            stringResource(Res.string.exerciseForm_error_required, stringResource(problem.field.label))
        }

        is EntryProblem.MustBeNumber -> {
            stringResource(Res.string.exerciseForm_error_mustBeNumber, stringResource(problem.field.label))
        }

        is EntryProblem.MustBeAtLeast -> {
            stringResource(
                Res.string.exerciseForm_error_mustBeAtLeast,
                stringResource(problem.field.label),
                jsNumber(problem.min),
            )
        }

        is EntryProblem.MustBeAtMost -> {
            stringResource(
                Res.string.exerciseForm_error_mustBeAtMost,
                stringResource(problem.field.label),
                jsNumber(problem.max),
            )
        }

        is EntryProblem.MustBeWhole -> {
            stringResource(Res.string.exerciseForm_error_mustBeWhole, stringResource(problem.field.label))
        }

        EntryProblem.CardioNeedsOne -> {
            stringResource(Res.string.sessionEditor_error_cardioNeedsOne)
        }

        EntryProblem.FinishedNeedsARound -> {
            stringResource(Res.string.sessionEditor_error_finishedNeedsARound)
        }
    }

private val EntryField.label: StringResource
    get() =
        when (this) {
            EntryField.Reps -> Res.string.sessionEditor_field_reps
            EntryField.Load -> Res.string.sessionEditor_field_load
            EntryField.Rpe -> Res.string.sessionEditor_field_rpe
            EntryField.Hold -> Res.string.sessionEditor_field_hold
            EntryField.Rounds -> Res.string.sessionEditor_field_rounds
            EntryField.ExtraReps -> Res.string.sessionEditor_field_extraReps
            EntryField.Duration -> Res.string.sessionEditor_field_duration
            EntryField.Distance, EntryField.EntryDistance -> Res.string.sessionEditor_field_distance
            EntryField.Finished -> Res.string.sessionEditor_field_finished
            EntryField.Elapsed -> Res.string.sessionEditor_field_elapsed
        }

@Composable
internal fun refusalText(
    editor: Editor,
    library: Library,
): String? =
    editor.problem?.let { locatedText(it, editor, library) }
        ?: editor.failure?.let { stringResource(Res.string.common_saveFailed, it) }

/** "Push-ups, set 2: Fill in Reps.", the exercise's name the user's, verbatim. */
@Composable
private fun locatedText(
    located: LocatedProblem,
    editor: Editor,
    library: Library,
): String {
    val name = exerciseName(library.exercises, editor.drafts[located.draft].entry.exercise)
    val problem = problemText(located.problem)
    return located.row?.let { stringResource(Res.string.sessionEditor_problemInSet, "${it + 1}", name, problem) }
        ?: stringResource(Res.string.sessionEditor_problemIn, name, problem)
}
