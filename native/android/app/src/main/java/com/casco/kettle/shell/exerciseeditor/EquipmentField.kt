package com.casco.kettle.shell.exerciseeditor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import com.casco.kettle.domain.knownEquipment
import com.casco.kettle.domain.resolveEquipment
import com.casco.kettle.shell.form.FieldKind
import com.casco.kettle.shell.form.FieldOptions
import com.casco.kettle.shell.form.FormField
import com.casco.kettle.shell.form.RemoveButton
import com.casco.kettle.shell.i18n.equipmentText
import com.casco.kettle.shell.list.ListRow
import com.casco.kettle.shell.list.ListRowSeparator
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.shell.theme.TypeIcon
import com.casco.kettle.ui.i18n.pluralText
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.exerciseEditor_equipmentAdd
import com.casco.kettle.ui.res.exerciseEditor_equipmentAddTyped
import com.casco.kettle.ui.res.exerciseEditor_equipmentAsTyped
import com.casco.kettle.ui.res.exerciseEditor_equipmentKnown
import com.casco.kettle.ui.res.exerciseEditor_equipmentOptional
import com.casco.kettle.ui.res.exerciseEditor_equipmentPlaceholder
import com.casco.kettle.ui.res.exerciseEditor_equipmentRemove
import com.casco.kettle.ui.res.exerciseEditor_equipmentTooLong
import com.casco.kettle.ui.res.exerciseEditor_equipmentTooLong_zero
import com.casco.kettle.ui.res.exerciseEditor_equipmentTooMany
import com.casco.kettle.ui.res.exerciseEditor_equipmentTooMany_zero
import com.casco.kettle.ui.res.exerciseEditor_equipmentYours
import com.casco.kettle.ui.res.icon_add
import org.jetbrains.compose.resources.stringResource

/**
 * The exercise's equipment (#395), as rows rather than chips, as the design session chose: each item a
 * row with its ×, then an "Add equipment…" field whose suggestions open under it as rows too, pushing
 * the form down rather than floating over it, so TalkBack reaches them in reading order. The last
 * suggestion adds what was typed as the user's own; the keyboard's Done does the same. [entry] holds
 * what's typed, for the editor to see. [own] is the
 * user's own items from the rest of the library (`ownEquipment`), [known] the vocabulary's keys and
 * names (`knownEquipmentNames`). Optional: an empty list saves, and is left out of the file.
 */
@Composable
internal fun EquipmentField(
    context: FieldContext,
    entry: EquipmentEntry,
    known: Map<String, String>,
    own: List<String>,
) {
    val draft = context.draft
    val add = { text: String -> entry.add(text, context, known, own) }
    Label(stringResource(Res.string.exerciseEditor_equipmentOptional), compact = false)
    draft.equipment.forEach { item ->
        ItemRow(item) {
            context.onChange(draft.copy(equipment = draft.equipment - item))
            entry.refused = null
        }
        ListRowSeparator()
    }
    Column(Modifier.padding(top = if (draft.equipment.isEmpty()) 0.dp else Spacing.two)) {
        FormField(
            entry.typed,
            { entry.typed = it },
            name = stringResource(Res.string.exerciseEditor_equipmentPlaceholder),
            placeholder = stringResource(Res.string.exerciseEditor_equipmentPlaceholder),
            FieldOptions(kind = FieldKind.Text, onDone = { add(entry.typed) }),
        )
    }
    entry.refused?.let { RefusedText(it) }
    val typed = entry.typed
    val suggestions = equipmentSuggestions(typed, known, own, draft.equipment)
    // Hairlines between the rows, never after the last: the form below starts there.
    suggestions.forEachIndexed { index, suggestion ->
        if (index > 0) ListRowSeparator()
        SuggestionRow(known[suggestion.item] ?: suggestion.item, sourceText(suggestion)) { add(suggestion.item) }
    }
    if (offersTyped(typed, suggestions, known, own, draft.equipment)) {
        if (suggestions.isNotEmpty()) ListRowSeparator()
        val text = typed.trim()
        SuggestionRow(
            stringResource(Res.string.exerciseEditor_equipmentAddTyped, text),
            stringResource(Res.string.exerciseEditor_equipmentAsTyped),
        ) { add(typed) }
    }
}

/**
 * What's typed in the field, and why its last add was refused: held by the editor rather than the
 * field (#634), so Save can refuse to drop text that was never added and the unsaved check can see it.
 * [onTyped] runs on every change to the text, which is what drops a refusal that named the old text.
 */
internal class EquipmentEntry(
    private val onTyped: () -> Unit = {},
) {
    private var text by mutableStateOf("")

    var typed: String
        get() = text
        set(value) {
            text = value
            refused = null
            onTyped()
        }

    var refused by mutableStateOf<EquipmentProblem?>(null)

    /**
     * [value] added to [context]'s draft, as Done adds it ([addEquipment]): the field emptied, or kept
     * with why the add was refused, which is also returned.
     */
    fun add(
        value: String,
        context: FieldContext,
        known: Map<String, String>,
        own: List<String>,
    ): EquipmentProblem? {
        val draft = context.draft
        return when (val result = addEquipment(draft.equipment, value, known, own)) {
            is EquipmentAdd.Added -> {
                context.onChange(draft.copy(equipment = result.equipment))
                typed = ""
                null
            }

            EquipmentAdd.Unchanged -> {
                typed = ""
                null
            }

            is EquipmentAdd.Refused -> {
                refused = result.problem
                result.problem
            }
        }
    }
}

/**
 * Whether the last row offers [typed] as the user's own: not before anything is typed, and not where
 * it's not the user's own at all: a known item by its key or its name, one of their [own], already a
 * suggestion, or already on the list, by what it would store ([resolveEquipment]).
 */
private fun offersTyped(
    typed: String,
    suggestions: List<EquipmentSuggestion>,
    known: Map<String, String>,
    own: List<String>,
    current: List<String>,
): Boolean {
    val item = resolveEquipment(typed.trim(), known, own)
    val key = equipmentMatchKey(item)
    return key.isNotEmpty() &&
        knownEquipment(item, known.keys) == null &&
        (suggestions.map { it.item } + current).none { equipmentMatchKey(it) == key }
}

@Composable
private fun sourceText(suggestion: EquipmentSuggestion): String =
    stringResource(
        if (suggestion.source == EquipmentSource.Known) {
            Res.string.exerciseEditor_equipmentKnown
        } else {
            Res.string.exerciseEditor_equipmentYours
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
    RemoveButton(stringResource(Res.string.exerciseEditor_equipmentRemove, shown), onClick = onRemove)
}

/** A row that adds an item: its +, its name, and where the item comes from under it. */
@Composable
private fun SuggestionRow(
    name: String,
    source: String,
    onAdd: () -> Unit,
) = Column(
    Modifier.clickable(
        onClickLabel = stringResource(Res.string.exerciseEditor_equipmentAdd),
        role = Role.Button,
        onClick = onAdd,
    ),
) {
    ListRow {
        TypeIcon(Res.drawable.icon_add, KettleType.default, KettleTheme.colors.textSecondary)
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
                Res.plurals.exerciseEditor_equipmentTooMany,
                Res.string.exerciseEditor_equipmentTooMany_zero,
                MAX_EQUIPMENT_ITEMS,
            )
        }

        EquipmentProblem.TooLong -> {
            pluralText(
                Res.plurals.exerciseEditor_equipmentTooLong,
                Res.string.exerciseEditor_equipmentTooLong_zero,
                MAX_EQUIPMENT_LENGTH,
            )
        }
    }
