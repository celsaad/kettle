package com.casco.kettle.shell.exerciseeditor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.ConfigField
import com.casco.kettle.domain.ConfigProblem
import com.casco.kettle.domain.ExerciseDraft
import com.casco.kettle.domain.ExerciseProblem
import com.casco.kettle.domain.ExerciseType
import com.casco.kettle.domain.FORM_TYPES
import com.casco.kettle.domain.FieldName
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.domain.configFields
import com.casco.kettle.domain.jsNumber
import com.casco.kettle.shell.form.FieldKind
import com.casco.kettle.shell.form.FieldOptions
import com.casco.kettle.shell.form.FormField
import com.casco.kettle.shell.form.withUnit
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.common_couldNotDeriveId
import com.casco.kettle.ui.res.common_name
import com.casco.kettle.ui.res.common_nameRequired
import com.casco.kettle.ui.res.exerciseEditor_equipmentPending
import com.casco.kettle.ui.res.exerciseEditor_namePlaceholder
import com.casco.kettle.ui.res.exerciseEditor_nameTaken
import com.casco.kettle.ui.res.exerciseEditor_nextUnavailable
import com.casco.kettle.ui.res.exerciseEditor_notesOptional
import com.casco.kettle.ui.res.exerciseEditor_notesPlaceholder
import com.casco.kettle.ui.res.exerciseEditor_optional
import com.casco.kettle.ui.res.exerciseEditor_type
import com.casco.kettle.ui.res.exerciseForm_error_holdMaxBelowMin
import com.casco.kettle.ui.res.exerciseForm_error_holdMaxNeedsMin
import com.casco.kettle.ui.res.exerciseForm_error_mustBeAtLeast
import com.casco.kettle.ui.res.exerciseForm_error_mustBeAtMost
import com.casco.kettle.ui.res.exerciseForm_error_mustBeNumber
import com.casco.kettle.ui.res.exerciseForm_error_mustBeWhole
import com.casco.kettle.ui.res.exerciseForm_error_repsMaxBelowMin
import com.casco.kettle.ui.res.exerciseForm_error_required
import com.casco.kettle.ui.res.exerciseForm_error_tooManyIntervals
import com.casco.kettle.ui.res.exerciseForm_field_distance
import com.casco.kettle.ui.res.exerciseForm_field_duration
import com.casco.kettle.ui.res.exerciseForm_field_hold
import com.casco.kettle.ui.res.exerciseForm_field_holdMax
import com.casco.kettle.ui.res.exerciseForm_field_interval
import com.casco.kettle.ui.res.exerciseForm_field_rest
import com.casco.kettle.ui.res.exerciseForm_field_rounds
import com.casco.kettle.ui.res.exerciseForm_field_sets
import com.casco.kettle.ui.res.exerciseForm_field_targetReps
import com.casco.kettle.ui.res.exerciseForm_field_targetRepsMax
import com.casco.kettle.ui.res.exerciseForm_field_timeCap
import com.casco.kettle.ui.res.exerciseForm_field_total
import com.casco.kettle.ui.res.exerciseForm_field_weight
import com.casco.kettle.ui.res.exerciseForm_field_work
import com.casco.kettle.ui.res.exerciseForm_optionalField
import com.casco.kettle.ui.res.exerciseForm_type_amrap
import com.casco.kettle.ui.res.exerciseForm_type_cardio
import com.casco.kettle.ui.res.exerciseForm_type_emom
import com.casco.kettle.ui.res.exerciseForm_type_forTime
import com.casco.kettle.ui.res.exerciseForm_type_hiit
import com.casco.kettle.ui.res.exerciseForm_type_hold
import com.casco.kettle.ui.res.exerciseForm_type_loadedDistance
import com.casco.kettle.ui.res.exerciseForm_type_reps
import com.casco.kettle.ui.res.exerciseForm_type_rest
import com.casco.kettle.ui.res.overrideEditor_restPerExercise
import com.casco.kettle.ui.res.overrideEditor_restPerRound
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * An exercise's name, type and config, as one form both the editor (#241) and the workout
 * editor's quick-add use, rather than RN's two copies that drifted. It holds nothing: [draft] is the
 * caller's, and every keystroke comes back through [onChange], so the caller decides what Save does.
 * [ExerciseNotesField] follows it, wherever the caller puts it.
 *
 * [compact] is the quick-add's smaller layout, in a card on the workout editor's picker, and puts the
 * keyboard on the name: it opens on a tap that means "a new one called…".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseFormFields(
    draft: ExerciseDraft,
    onChange: (ExerciseDraft) -> Unit,
    units: UnitSystem,
    compact: Boolean = false,
) {
    val look = fieldLook(compact)
    val nameFocus = remember { FocusRequester() }
    if (compact) LaunchedEffect(Unit) { nameFocus.requestFocus() }

    Column {
        Label(stringResource(Res.string.common_name), compact)
        FormField(
            draft.name,
            { onChange(draft.copy(name = it)) },
            name = stringResource(Res.string.common_name),
            placeholder = stringResource(Res.string.exerciseEditor_namePlaceholder),
            look.copy(kind = FieldKind.Text, focus = nameFocus),
        )

        Label(stringResource(Res.string.exerciseEditor_type), compact)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(if (compact) Spacing.one else Spacing.two - 2.dp),
        ) {
            for (type in FORM_TYPES) {
                TypePill(type, type == draft.type, compact) { onChange(draft.copy(type = type)) }
            }
        }

        Column(Modifier.padding(top = if (compact) 2.dp else Spacing.two)) {
            for (field in configFields(draft.type)) ConfigInput(field, draft, onChange, units, compact)
        }
    }
}

/**
 * The form's notes, apart from [ExerciseFormFields] so the editor can put the drawing between the
 * config and them, where RN's sat. The sheet's notes are a box to write a cue in; the quick-add's a
 * line, as RN's were.
 */
@Composable
fun ExerciseNotesField(
    draft: ExerciseDraft,
    onChange: (ExerciseDraft) -> Unit,
    compact: Boolean = false,
) {
    val look = fieldLook(compact)
    Label(stringResource(Res.string.exerciseEditor_notesOptional), compact)
    FormField(
        draft.notes,
        { onChange(draft.copy(notes = it)) },
        name = stringResource(Res.string.exerciseEditor_notesOptional),
        placeholder = stringResource(Res.string.exerciseEditor_notesPlaceholder),
        if (compact) look.copy(kind = FieldKind.Text) else look.copy(kind = FieldKind.Notes, minHeight = NOTES_HEIGHT),
    )
}

/** The quick-add's fields are smaller, and fill with the background, since they sit in a card. */
@Composable
internal fun fieldLook(compact: Boolean) =
    if (compact) {
        FieldOptions(minHeight = 44.dp, fill = KettleTheme.colors.background)
    } else {
        FieldOptions(fill = KettleTheme.colors.backgroundElement)
    }

/**
 * One type to choose. The pill is RN's size, inside a 44dp target that grows with the reader's text
 * size. [locked], the reason an existing exercise's type can't change (#441), dims it, and
 * `selectable` then announces it disabled, with the reason as its state, so a locked type isn't a
 * control that looks dimmed and still says it can be tapped.
 */
@Composable
internal fun TypePill(
    type: ExerciseType,
    active: Boolean,
    compact: Boolean,
    locked: String? = null,
    onSelect: () -> Unit,
) {
    val colors = KettleTheme.colors
    val enabled = locked == null
    Box(
        Modifier
            .heightIn(min = 44.dp)
            .clip(PillShape)
            .selectable(selected = active, enabled = enabled, role = Role.Button, onClick = onSelect)
            .semantics { locked?.let { stateDescription = it } }
            .alpha(if (enabled) 1f else DISABLED_ALPHA),
        contentAlignment = Alignment.Center,
    ) {
        val pill =
            Modifier
                .clip(PillShape)
                .then(
                    if (active) {
                        Modifier.background(colors.text)
                    } else {
                        Modifier.background(if (compact) colors.background else colors.backgroundElement).border(
                            1.dp,
                            colors.lineStrong,
                            PillShape,
                        )
                    },
                ).padding(horizontal = if (compact) Spacing.two - 2.dp else Spacing.three - 3.dp, vertical = 7.dp)
        Text(
            stringResource(type.label),
            pill,
            style = KettleType.small,
            color = if (active) colors.onAccent else colors.textSecondary,
        )
    }
}

@Composable
internal fun ConfigInput(
    field: ConfigField,
    draft: ExerciseDraft,
    onChange: (ExerciseDraft) -> Unit,
    units: UnitSystem,
    compact: Boolean,
) {
    val named = fieldName(field, units)
    Label(withOptional(field, named), compact)
    FormField(
        draft.values[field.key].orEmpty(),
        { onChange(draft.copy(values = draft.values + (field.key to it))) },
        name = named,
        placeholder = "0",
        fieldLook(compact),
    )
}

/** [field]'s name with its unit, "Weight (lb)": the number means nothing without it. */
@Composable
internal fun fieldName(
    field: ConfigField,
    units: UnitSystem,
): String = withUnit(stringResource(field.name.label), field.unit, units)

/** [named], marked optional if [field] is: "Hold (max) (sec) · optional". A required field's is unchanged. */
@Composable
internal fun withOptional(
    field: ConfigField,
    named: String,
): String =
    if (field.optional) {
        stringResource(Res.string.exerciseForm_optionalField, named, stringResource(Res.string.exerciseEditor_optional))
    } else {
        named
    }

@Composable
internal fun Label(
    text: String,
    compact: Boolean,
) = Text(
    text,
    Modifier.padding(
        top = if (compact) Spacing.two - 2.dp else Spacing.three - 2.dp,
        bottom = if (compact) 4.dp else Spacing.one,
    ),
    style = KettleType.small,
    color = KettleTheme.colors.textSecondary,
)

/** Why Save refused, in words: the name's problems, the config's, or the equipment's. */
@Composable
fun exerciseProblemText(problem: ExerciseProblem): String =
    when (problem) {
        ExerciseProblem.NameRequired -> stringResource(Res.string.common_nameRequired)

        ExerciseProblem.NoId -> stringResource(Res.string.common_couldNotDeriveId)

        is ExerciseProblem.Config -> configProblemText(problem.problem)

        is ExerciseProblem.NameTaken -> stringResource(Res.string.exerciseEditor_nameTaken, problem.existing.name)

        is ExerciseProblem.Equipment -> equipmentProblemText(problem.problem)

        is ExerciseProblem.EquipmentPending -> stringResource(Res.string.exerciseEditor_equipmentPending, problem.text)

        // The picker offers only links that Save takes, so this is a link the library changed under it.
        is ExerciseProblem.Ladder -> stringResource(Res.string.exerciseEditor_nextUnavailable)
    }

/** Why a config can't be saved, in words: the exercise form's, and the override panel's (#243). */
@Composable
internal fun configProblemText(problem: ConfigProblem): String =
    when (problem) {
        is ConfigProblem.Required -> {
            stringResource(Res.string.exerciseForm_error_required, stringResource(problem.field.label))
        }

        is ConfigProblem.MustBeNumber -> {
            stringResource(Res.string.exerciseForm_error_mustBeNumber, stringResource(problem.field.label))
        }

        is ConfigProblem.MustBeAtLeast -> {
            stringResource(
                Res.string.exerciseForm_error_mustBeAtLeast,
                stringResource(problem.field.label),
                jsNumber(problem.min),
            )
        }

        is ConfigProblem.MustBeAtMost -> {
            stringResource(
                Res.string.exerciseForm_error_mustBeAtMost,
                stringResource(problem.field.label),
                jsNumber(problem.max),
            )
        }

        is ConfigProblem.MustBeWhole -> {
            stringResource(Res.string.exerciseForm_error_mustBeWhole, stringResource(problem.field.label))
        }

        is ConfigProblem.TooManyIntervals -> {
            stringResource(Res.string.exerciseForm_error_tooManyIntervals, problem.max)
        }

        ConfigProblem.RepsMaxBelowMin -> {
            stringResource(Res.string.exerciseForm_error_repsMaxBelowMin)
        }

        ConfigProblem.HoldMaxNeedsMin -> {
            stringResource(Res.string.exerciseForm_error_holdMaxNeedsMin)
        }

        ConfigProblem.HoldMaxBelowMin -> {
            stringResource(Res.string.exerciseForm_error_holdMaxBelowMin)
        }
    }

internal val ExerciseType.label: StringResource
    get() =
        when (this) {
            ExerciseType.Reps -> Res.string.exerciseForm_type_reps
            ExerciseType.TimedHold -> Res.string.exerciseForm_type_hold
            ExerciseType.LoadedDistance -> Res.string.exerciseForm_type_loadedDistance
            ExerciseType.Hiit -> Res.string.exerciseForm_type_hiit
            ExerciseType.Emom -> Res.string.exerciseForm_type_emom
            ExerciseType.Amrap -> Res.string.exerciseForm_type_amrap
            ExerciseType.ForTime -> Res.string.exerciseForm_type_forTime
            ExerciseType.Cardio -> Res.string.exerciseForm_type_cardio
            ExerciseType.Rest -> Res.string.exerciseForm_type_rest
        }

internal val FieldName.label: StringResource
    get() =
        when (this) {
            FieldName.Work -> Res.string.exerciseForm_field_work

            FieldName.Rest -> Res.string.exerciseForm_field_rest

            FieldName.Rounds -> Res.string.exerciseForm_field_rounds

            FieldName.Interval -> Res.string.exerciseForm_field_interval

            FieldName.Total -> Res.string.exerciseForm_field_total

            FieldName.TargetReps -> Res.string.exerciseForm_field_targetReps

            FieldName.TargetRepsMax -> Res.string.exerciseForm_field_targetRepsMax

            FieldName.TimeCap -> Res.string.exerciseForm_field_timeCap

            FieldName.Sets -> Res.string.exerciseForm_field_sets

            FieldName.Weight -> Res.string.exerciseForm_field_weight

            FieldName.Hold -> Res.string.exerciseForm_field_hold

            FieldName.HoldMax -> Res.string.exerciseForm_field_holdMax

            FieldName.Duration -> Res.string.exerciseForm_field_duration

            FieldName.Distance -> Res.string.exerciseForm_field_distance

            // These two carry their unit in the label, so a problem names them as the panel shows them.
            FieldName.RestPerExercise -> Res.string.overrideEditor_restPerExercise

            FieldName.RestPerRound -> Res.string.overrideEditor_restPerRound
        }

private val PillShape = RoundedCornerShape(percent = 50)

/** RN's `opacity: 0.5` on a locked pill. */
private const val DISABLED_ALPHA = 0.5f

private val NOTES_HEIGHT = 90.dp
