package com.casco.kettle.shell.exerciseeditor

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.Exercise
import com.casco.kettle.domain.ExerciseDraft
import com.casco.kettle.domain.ExerciseProblem
import com.casco.kettle.domain.ExerciseSubmit
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.domain.submitExercise
import com.casco.kettle.shell.R
import com.casco.kettle.shell.form.EditorButtons
import com.casco.kettle.shell.form.SmallButton
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing

/**
 * The exercise form's mini version, as RN's new-exercise form was: embedded in the workout editor's
 * pickers rather than opening the editor, since the workout being built is unsaved, and leaving it
 * would lose it. Built on the editor's own [ExerciseFormFields] and `submitExercise`, so the checks
 * the editor runs are the checks this runs; RN's copy had fallen behind on both.
 *
 * Only ever creates, so the type stays open and there is no stored weight to guard. Writes nothing
 * itself: [NewExerciseActions.create] gets the built exercise, and the caller writes it. A name one of
 * [exercises] already has is refused (#609), with [NewExerciseActions.useExisting] to take that one instead.
 *
 * [state] is what's typed. A caller that can dispose the form while it is still open, as the workout
 * editor's list does to whatever is scrolled out of view, holds it, so the values come back with it.
 */
@Composable
fun NewExerciseForm(
    units: UnitSystem,
    exercises: List<Exercise>,
    actions: NewExerciseActions,
    state: NewExerciseFormState = remember { NewExerciseFormState() },
) {
    val colors = KettleTheme.colors
    var draft by state::draft
    var problem by state::problem

    Column(
        Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .border(1.dp, colors.border, CardShape)
            .padding(Spacing.two + 4.dp),
    ) {
        ExerciseFormFields(draft, { draft = it }, units, compact = true)
        ExerciseNotesField(draft, { draft = it }, compact = true)
        problem?.let {
            Text(
                exerciseProblemText(it),
                Modifier.padding(top = Spacing.two - 2.dp),
                style = KettleType.small,
                color = colors.accentText,
            )
            (it as? ExerciseProblem.NameTaken)?.let { taken ->
                SmallButton(
                    stringResource(R.string.workoutEditor_useExisting, taken.existing.name),
                    colors.accentText,
                    Modifier.padding(top = Spacing.two - 2.dp),
                ) { actions.useExisting(taken.existing) }
            }
        }
        EditorButtons(
            stringResource(R.string.workoutEditor_createAndAdd),
            onCancel = actions.cancel,
            onPrimary = {
                when (val submitted = submitExercise(draft, null, units, exercises)) {
                    is ExerciseSubmit.Refused -> problem = submitted.problem
                    is ExerciseSubmit.Built -> actions.create(submitted.exercise)
                }
            },
            compact = true,
        )
    }
}

/** What the quick-add form's buttons do: Create, "Use the existing" on a taken name, and Cancel. */
class NewExerciseActions(
    val create: (Exercise) -> Unit,
    val useExisting: (Exercise) -> Unit,
    val cancel: () -> Unit,
)

/** What the quick-add form holds: the draft, and why its Create refused. */
class NewExerciseFormState {
    private var drafted by mutableStateOf(ExerciseDraft.New)

    /** What's typed. A new name drops a taken-name refusal: "Use the existing" named the old one. */
    var draft: ExerciseDraft
        get() = drafted
        set(value) {
            if (value.name != drafted.name && problem is ExerciseProblem.NameTaken) problem = null
            drafted = value
        }
    var problem by mutableStateOf<ExerciseProblem?>(null)
}

private val CardShape = RoundedCornerShape(14.dp)
