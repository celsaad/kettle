package com.casco.kettle.shell.exerciseeditor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.EquipmentAdd
import com.casco.kettle.domain.EquipmentProblem
import com.casco.kettle.domain.EquipmentSource
import com.casco.kettle.domain.EquipmentSuggestion
import com.casco.kettle.domain.MAX_EQUIPMENT_ITEMS
import com.casco.kettle.domain.MAX_EQUIPMENT_LENGTH
import com.casco.kettle.domain.addEquipment
import com.casco.kettle.domain.equipmentMatchKey
import com.casco.kettle.domain.equipmentSuggestions
import com.casco.kettle.shell.R
import com.casco.kettle.shell.form.FieldKind
import com.casco.kettle.shell.form.FieldOptions
import com.casco.kettle.shell.form.FormField
import com.casco.kettle.shell.form.RemoveButton
import com.casco.kettle.shell.i18n.equipmentText
import com.casco.kettle.shell.i18n.pluralText
import com.casco.kettle.shell.list.ListRow
import com.casco.kettle.shell.list.ListRowSeparator
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.shell.theme.TypeIcon

/**
 * The exercise's equipment (#395), as rows rather than chips, as the design session chose: each item a
 * row with its ×, then an "Add equipment…" field whose suggestions open under it as rows too, pushing
 * the form down rather than floating over it, so TalkBack reaches them in reading order. The last
 * suggestion adds what was typed as the user's own; the keyboard's Done does the same. [own] is the
 * user's own items from the rest of the library (`ownEquipment`), [known] the vocabulary's keys and
 * names (`knownEquipmentNames`). Optional: an empty list saves, and is left out of the file.
 */
@Composable
internal fun EquipmentField(
    context: FieldContext,
    known: Map<String, String>,
    own: List<String>,
) {
    val draft = context.draft
    var typed by rememberSaveable { mutableStateOf("") }
    var refused by remember { mutableStateOf<EquipmentProblem?>(null) }
    val add = { text: String ->
        when (val result = addEquipment(draft.equipment, text, known.keys, own)) {
            is EquipmentAdd.Added -> {
                context.onChange(draft.copy(equipment = result.equipment))
                typed = ""
                refused = null
            }

            EquipmentAdd.Unchanged -> {
                typed = ""
                refused = null
            }

            is EquipmentAdd.Refused -> {
                refused = result.problem
            }
        }
    }
    Label(stringResource(R.string.exerciseEditor_equipmentOptional), compact = false)
    draft.equipment.forEach { item ->
        ItemRow(item) {
            context.onChange(draft.copy(equipment = draft.equipment - item))
            refused = null
        }
        ListRowSeparator()
    }
    Column(Modifier.padding(top = if (draft.equipment.isEmpty()) 0.dp else Spacing.two)) {
        FormField(
            typed,
            {
                typed = it
                refused = null
            },
            name = stringResource(R.string.exerciseEditor_equipmentPlaceholder),
            placeholder = stringResource(R.string.exerciseEditor_equipmentPlaceholder),
            FieldOptions(kind = FieldKind.Text, onDone = { add(typed) }),
        )
    }
    refused?.let { RefusedText(it) }
    val suggestions = equipmentSuggestions(typed, known, own, draft.equipment)
    suggestions.forEach { suggestion ->
        val name = if (suggestion.source == EquipmentSource.Known) known.getValue(suggestion.item) else suggestion.item
        SuggestionRow(name, sourceText(suggestion)) { add(suggestion.item) }
        ListRowSeparator()
    }
    if (offersTyped(typed, suggestions, known, draft.equipment)) {
        val text = typed.trim()
        SuggestionRow(
            stringResource(R.string.exerciseEditor_equipmentAddTyped, text),
            stringResource(R.string.exerciseEditor_equipmentAsTyped),
        ) { add(typed) }
    }
}

/**
 * Whether the last row offers [typed] as the user's own: not before anything is typed, and not where
 * it's already a suggestion, by its stored item or its name as shown, or already on the list.
 */
private fun offersTyped(
    typed: String,
    suggestions: List<EquipmentSuggestion>,
    known: Map<String, String>,
    current: List<String>,
): Boolean {
    val key = equipmentMatchKey(typed)
    if (key.isEmpty()) return false
    val shown = suggestions.map { known[it.item] ?: it.item }
    return (suggestions.map { it.item } + shown + current).none { equipmentMatchKey(it) == key }
}

@Composable
private fun sourceText(suggestion: EquipmentSuggestion): String =
    stringResource(
        if (suggestion.source == EquipmentSource.Known) {
            R.string.exerciseEditor_equipmentKnown
        } else {
            R.string.exerciseEditor_equipmentYours
        },
    )

/** One item on the list, as the reader sees it, and its ×, named for the item. */
@Composable
private fun ItemRow(
    item: String,
    onRemove: () -> Unit,
) = ListRow {
    val shown = equipmentText(item)
    Text(shown, Modifier.weight(1f), style = KettleType.rowLabel, color = KettleTheme.colors.text)
    RemoveButton(stringResource(R.string.exerciseEditor_equipmentRemove, shown), onClick = onRemove)
}

/** A row that adds an item: its +, its name, and where the item comes from under it. */
@Composable
private fun SuggestionRow(
    name: String,
    source: String,
    onAdd: () -> Unit,
) = Column(
    Modifier.clickable(
        onClickLabel = stringResource(R.string.exerciseEditor_equipmentAdd),
        role = Role.Button,
        onClick = onAdd,
    ),
) {
    ListRow {
        TypeIcon(R.drawable.icon_add, KettleType.default, KettleTheme.colors.textSecondary)
        Column(Modifier.weight(1f)) {
            Text(name, style = KettleType.rowLabel, color = KettleTheme.colors.text)
            Text(source, style = KettleType.small, color = KettleTheme.colors.textSecondary)
        }
    }
}

/** Why an add was refused, said as it appears: the field keeps what was typed, to be shortened. */
@Composable
private fun RefusedText(problem: EquipmentProblem) =
    Text(
        equipmentProblemText(problem),
        Modifier.padding(top = Spacing.one).semantics { liveRegion = LiveRegionMode.Polite },
        style = KettleType.small,
        color = KettleTheme.colors.accentText,
    )

/** An equipment ceiling, in words: the add's refusal, and Save's. */
@Composable
internal fun equipmentProblemText(problem: EquipmentProblem): String =
    when (problem) {
        EquipmentProblem.TooMany -> {
            pluralText(
                R.plurals.exerciseEditor_equipmentTooMany,
                R.string.exerciseEditor_equipmentTooMany_zero,
                MAX_EQUIPMENT_ITEMS,
            )
        }

        EquipmentProblem.TooLong -> {
            pluralText(
                R.plurals.exerciseEditor_equipmentTooLong,
                R.string.exerciseEditor_equipmentTooLong_zero,
                MAX_EQUIPMENT_LENGTH,
            )
        }
    }
