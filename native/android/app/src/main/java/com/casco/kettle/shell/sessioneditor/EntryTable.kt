package com.casco.kettle.shell.sessioneditor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.EntryField
import com.casco.kettle.domain.FLAG_ON
import com.casco.kettle.domain.SECONDS_STEP
import com.casco.kettle.domain.SetForm
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.domain.canAddSet
import com.casco.kettle.domain.entryLevelFields
import com.casco.kettle.domain.isZeroForm
import com.casco.kettle.domain.jsNumber
import com.casco.kettle.domain.wholeSeconds
import com.casco.kettle.shell.form.BLANK
import com.casco.kettle.shell.form.DurationDialog
import com.casco.kettle.shell.form.InlineField
import com.casco.kettle.shell.form.RemoveButton
import com.casco.kettle.shell.i18n.formatClock
import com.casco.kettle.shell.library.ExerciseBadge
import com.casco.kettle.shell.list.ListRowSeparator
import com.casco.kettle.shell.list.TextAction
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.sessionEditor_addSet
import com.casco.kettle.ui.res.sessionEditor_addSetTo
import com.casco.kettle.ui.res.sessionEditor_cellValue
import com.casco.kettle.ui.res.sessionEditor_colHeld
import com.casco.kettle.ui.res.sessionEditor_colSet
import com.casco.kettle.ui.res.sessionEditor_noValue
import com.casco.kettle.ui.res.sessionEditor_removeEntryOf
import com.casco.kettle.ui.res.sessionEditor_removeSetOf
import com.casco.kettle.ui.res.sessionEditor_setLabel
import com.casco.kettle.ui.res.sessionEditor_zeroRemoved
import org.jetbrains.compose.resources.stringResource

/**
 * One exercise as a table (#442): its name and type, a header row, a row per set, the set's number,
 * each value underlined to say a tap changes it, and its ×; then "+ Add a set" where it logs sets.
 */
@Composable
internal fun EntryTable(context: TableContext) {
    val colors = KettleTheme.colors
    Column(Modifier.padding(top = Spacing.four)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.two)) {
            // User data, verbatim. It takes the leftover width and ellipsizes rather than push the badge off.
            Text(
                context.name,
                Modifier.weight(1f),
                style = KettleType.rowTitle,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            ExerciseBadge(context.draft.entry)
        }
        for (field in entryLevelFields(context.draft.entry)) EntryLevelRow(context, field)
        HeaderRow(context)
        context.draft.forms.forEachIndexed { row, form -> SetRow(context, row, form) }
        if (context.draft.canAddSet) {
            TextAction(
                stringResource(Res.string.sessionEditor_addSet),
                KettleType.smallMedium,
                colors.text,
                onClick = { context.editor.addSet(context.index) },
                // Every table has one: the exercise is what tells them apart.
                label = stringResource(Res.string.sessionEditor_addSetTo, context.name),
            )
        }
    }
}

/**
 * A value the entry holds once rather than per set, a loaded distance's "Distance (m)" (#677): its label
 * and its value on one row above the table, edited as a cell is, and named by the exercise, since no set
 * owns it.
 */
@Composable
private fun EntryLevelRow(
    context: TableContext,
    field: EntryField,
) {
    val editor = context.editor
    val label = fieldLabel(field, context.units)
    val name = setFieldName(context.name, label)
    val value = context.draft.entryValues[field].orEmpty()
    val key = CellKey(context.index, ENTRY_ROW, field)
    Row(
        Modifier.fillMaxWidth().padding(top = Spacing.two).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = KettleType.small, color = KettleTheme.colors.textSecondary)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            if (editor.editingCell == key) {
                InlineField(value, name, { editor.setEntryField(context.index, field, it) }) { editor.stopEditing(key) }
            } else {
                ShownValue(shown(field, value), name, value.isBlank()) { editor.startEditing(key) }
            }
        }
        Box(Modifier.width(REMOVE_WIDTH))
    }
}

/** "Set | Reps | Load (lb) | Effort": a heading per column, and room where the × goes. */
@Composable
private fun HeaderRow(context: TableContext) {
    val colors = KettleTheme.colors
    Row(Modifier.padding(top = Spacing.two, bottom = Spacing.one), verticalAlignment = Alignment.CenterVertically) {
        if (context.perSet) {
            Text(
                stringResource(Res.string.sessionEditor_colSet),
                Modifier.width(setWidth()),
                style = KettleType.small,
                color = colors.textSecondary,
            )
        }
        for (field in context.fields) {
            Text(
                columnLabel(field, context.units),
                Modifier.weight(1f),
                style = KettleType.small,
                color = colors.textSecondary,
                textAlign = TextAlign.End,
            )
        }
        Box(Modifier.width(REMOVE_WIDTH))
    }
}

/** A hold's column is what was held, "Held"; any other is its field's name, with its unit. */
@Composable
private fun columnLabel(
    field: EntryField,
    units: UnitSystem,
): String = if (field == EntryField.Hold) stringResource(Res.string.sessionEditor_colHeld) else fieldLabel(field, units)

/** One set: its number, its values, its ×, and the zero hint while saving would drop it. */
@Composable
private fun SetRow(
    context: TableContext,
    row: Int,
    form: SetForm,
) {
    val colors = KettleTheme.colors
    val setLabel = stringResource(Res.string.sessionEditor_setLabel, row + 1)
    ListRowSeparator()
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        if (context.perSet) {
            Text("${row + 1}", Modifier.width(setWidth()), style = KettleType.default, color = colors.textSecondary)
        }
        for (field in context.fields) Cell(context, row, form, field, setLabel)
        // Named by its set and its exercise, "Remove set 2 of Back Squat": every row has the same ×.
        val remove =
            if (context.perSet) {
                stringResource(Res.string.sessionEditor_removeSetOf, "${row + 1}", context.name)
            } else {
                stringResource(Res.string.sessionEditor_removeEntryOf, context.name)
            }
        Box(Modifier.width(REMOVE_WIDTH), contentAlignment = Alignment.CenterEnd) {
            RemoveButton(remove) { context.editor.remove(context.index, row) }
        }
    }
    // Typing 0 is how a set gets cleared, and it goes on save, so it's said here, while it applies.
    if (isZeroForm(context.draft.entry, form, context.units, context.draft.entryValues)) {
        Text(
            stringResource(Res.string.sessionEditor_zeroRemoved),
            style = KettleType.small,
            color = colors.textSecondary,
        )
    }
}

/**
 * One value. Shown, it's underlined, a control named "Set 2 · Reps, 12" that a tap edits; one cell
 * edits at a time. A hold opens the time picker, the others a field that closes when it loses focus.
 */
@Composable
private fun RowScope.Cell(
    context: TableContext,
    row: Int,
    form: SetForm,
    field: EntryField,
    setLabel: String,
) {
    val editor = context.editor
    val label = columnLabel(field, context.units)
    // A one-result table has no set to name its cells by, so the exercise does: two HIIT tables'
    // "Rounds, 8" were the same words to TalkBack (#456).
    val name = setFieldName(if (context.perSet) setLabel else context.name, label)
    val value = form.values[field].orEmpty()
    val key = CellKey(context.index, row, field)
    val editing = editor.editingCell == key
    Box(Modifier.weight(1f).padding(start = Spacing.one), contentAlignment = Alignment.CenterEnd) {
        if (field.flag) {
            FlagSwitch(value == FLAG_ON, name) { editor.setFinished(context.index, row, it) }
        } else if (editing && !field.picksTime) {
            InlineField(value, name, { editor.setField(context.index, row, field, it) }) { editor.stopEditing(key) }
        } else {
            ShownValue(
                shown(field, value),
                name,
                value.isBlank(),
            ) { editor.startEditing(key) }
        }
    }
    if (editing && field.picksTime) {
        val seconds = value.toDoubleOrNull() ?: 0.0
        // A for time's logged time steps by the second, so 9:42 is reachable (#653); a hold's by five.
        val step = if (field == EntryField.Elapsed) 1 else SECONDS_STEP
        DurationDialog(name, seconds, step, onDone = {
            editor.stopEditing(key)
            if (it != seconds) editor.setField(context.index, row, field, jsNumber(it))
        }, onDismiss = { editor.stopEditing(key) })
    }
}

/** A hold as the clock reads it, "0:45"; a blank optional value as a dash; anything else as typed. */
private fun shown(
    field: EntryField,
    value: String,
): String =
    when {
        value.isBlank() -> BLANK
        field.picksTime -> value.toDoubleOrNull()?.let { formatClock(wholeSeconds(it).toDouble()) } ?: value
        else -> value
    }

/** A hold and a for time's time are picked as minutes and seconds, and shown as the clock reads them. */
private val EntryField.picksTime: Boolean get() = this == EntryField.Hold || this == EntryField.Elapsed

/**
 * A switch for an on-or-off field, a for time's Finished (#653): the whole cell flips it, and TalkBack hears
 * a switch named by the field, with its state. Settings' look, on the table's own colours.
 */
@Composable
private fun FlagSwitch(
    on: Boolean,
    name: String,
    onChange: (Boolean) -> Unit,
) {
    val colors = KettleTheme.colors
    Box(
        Modifier
            .heightIn(min = 44.dp)
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.CenterEnd,
    ) {
        Switch(
            checked = on,
            onCheckedChange = null,
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = colors.background,
                    checkedTrackColor = colors.text,
                    checkedBorderColor = colors.text,
                    uncheckedThumbColor = colors.textSecondary,
                    uncheckedTrackColor = colors.background,
                    uncheckedBorderColor = colors.textSecondary,
                ),
        )
    }
}

/** The value, dotted-underlined, the whole cell its target. Its name says the value, or "none". */
@Composable
private fun ShownValue(
    text: String,
    name: String,
    blank: Boolean,
    onTap: () -> Unit,
) {
    val colors = KettleTheme.colors
    val description =
        stringResource(
            Res.string.sessionEditor_cellValue,
            name,
            if (blank) stringResource(Res.string.sessionEditor_noValue) else text,
        )
    Box(
        Modifier
            // The whole cell, not just its digits: a "5" alone is a target a finger misses.
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clickable(onClick = onTap)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
            },
        contentAlignment = Alignment.CenterEnd,
    ) {
        Text(
            text,
            Modifier.drawBehind {
                val y = size.height - 1.dp.toPx()
                drawLine(
                    colors.textSecondary,
                    Offset(0f, y),
                    Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 2.dp.toPx())),
                )
            },
            style = KettleType.default,
            color = if (blank) colors.textSecondary else colors.text,
            textAlign = TextAlign.End,
        )
    }
}

/**
 * The set column: as wide as its heading, measured, and never under 36dp. A fixed width broke "Série"
 * mid-word at 200% text (#456, on the AVD), and a width in sp only guessed at the face's letters.
 */
@Composable
private fun setWidth(): Dp {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val heading = stringResource(Res.string.sessionEditor_colSet)
    val style = KettleType.small
    val px = remember(heading, style, density) { measurer.measure(heading, style).size.width }
    return maxOf(MIN_SET_WIDTH, with(density) { px.toDp() })
}

/** The row a [CellKey] names for a value the entry holds once, which no set row has. */
private const val ENTRY_ROW = -1

private val MIN_SET_WIDTH = 36.dp
private val REMOVE_WIDTH = 44.dp
