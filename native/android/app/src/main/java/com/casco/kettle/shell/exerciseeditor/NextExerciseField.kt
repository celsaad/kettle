package com.casco.kettle.shell.exerciseeditor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.Exercise
import com.casco.kettle.domain.ExerciseDraft
import com.casco.kettle.shell.R
import com.casco.kettle.shell.library.ExerciseBadge
import com.casco.kettle.shell.theme.Chevron
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing

/**
 * The exercise's `next:` (#715): the harder exercise to move on to, picked from [choices] (`nextChoices`,
 * same type and no loop) or none. Opens in place, as the program editor's workout picker does. The
 * names are the user's, verbatim. A link the choices don't hold, one a hand-written file left, still
 * shows by its id, so the field never claims "None" over what Save would write.
 */
@Composable
internal fun NextExerciseField(
    draft: ExerciseDraft,
    onChange: (ExerciseDraft) -> Unit,
    choices: List<Exercise>,
) {
    val colors = KettleTheme.colors
    val shape = RoundedCornerShape(10.dp)
    var open by rememberSaveable { mutableStateOf(false) }
    val toggle = { open = !open }
    val none = stringResource(R.string.exerciseEditor_nextNone)
    val chosen = draft.next?.let { id -> choices.firstOrNull { it.id == id }?.name ?: id }
    Label(stringResource(R.string.exerciseEditor_nextLabel), compact = false)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .border(1.dp, colors.lineStrong, shape)
            .clickable(role = Role.Button, onClick = toggle)
            .semantics { if (open) collapse { true.also { toggle() } } else expand { true.also { toggle() } } }
            .padding(horizontal = Spacing.two),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(chosen ?: none, Modifier.weight(1f), style = KettleType.smallMedium, color = colors.text)
        Chevron(expanded = open)
    }
    Text(
        stringResource(R.string.exerciseEditor_nextHint),
        Modifier.padding(top = Spacing.one),
        style = KettleType.small,
        color = colors.textSecondary,
    )
    if (!open) return
    // One group, so TalkBack counts the options ("1 of 4") as the program weeks' do.
    Column(
        Modifier.padding(top = Spacing.one).selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(Spacing.one),
    ) {
        Choice(none, null, draft.next == null) {
            onChange(draft.copy(next = null))
            open = false
        }
        for (exercise in choices) {
            Choice(exercise.name, exercise, draft.next == exercise.id) {
                onChange(draft.copy(next = exercise.id))
                open = false
            }
        }
    }
}

/** One option: a radio button, since exactly one of them is the link. */
@Composable
private fun Choice(
    name: String,
    exercise: Exercise?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = KettleTheme.colors
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(colors.backgroundElement)
            .border(1.dp, if (selected) colors.accent else colors.lineStrong, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = Spacing.two, vertical = Spacing.one),
        horizontalArrangement = Arrangement.spacedBy(Spacing.two),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, Modifier.weight(1f), style = KettleType.smallMedium, color = colors.text)
        exercise?.let { ExerciseBadge(it.config) }
    }
}
