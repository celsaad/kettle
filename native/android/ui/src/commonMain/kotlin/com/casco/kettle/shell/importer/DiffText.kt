package com.casco.kettle.shell.importer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.DiffLabel
import com.casco.kettle.domain.DiffValue
import com.casco.kettle.domain.FieldChange
import com.casco.kettle.domain.FieldUnit
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.shell.describe.equipmentListText
import com.casco.kettle.shell.exerciseeditor.label
import com.casco.kettle.shell.form.unitSuffix
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.shell.theme.TypeIcon
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.common_name
import com.casco.kettle.ui.res.format_metres
import com.casco.kettle.ui.res.format_minutes
import com.casco.kettle.ui.res.format_seconds
import com.casco.kettle.ui.res.format_weight
import com.casco.kettle.ui.res.icon_warning
import com.casco.kettle.ui.res.import_diff_blocks
import com.casco.kettle.ui.res.import_diff_blocksEdited
import com.casco.kettle.ui.res.import_diff_cleared
import com.casco.kettle.ui.res.import_diff_equipmentAdded
import com.casco.kettle.ui.res.import_diff_equipmentRemoved
import com.casco.kettle.ui.res.import_diff_exercises
import com.casco.kettle.ui.res.import_diff_next
import com.casco.kettle.ui.res.import_diff_notes
import com.casco.kettle.ui.res.import_diff_rowAccessibility
import com.casco.kettle.ui.res.import_diff_sameValues
import com.casco.kettle.ui.res.import_diff_type
import com.casco.kettle.ui.res.import_diff_unset
import com.casco.kettle.ui.res.import_diff_weeks
import com.casco.kettle.ui.res.import_diff_weeksAdded
import com.casco.kettle.ui.res.import_diff_weeksChanged
import com.casco.kettle.ui.res.import_diff_weeksLosing
import com.casco.kettle.ui.res.import_diff_weeksRemoved
import org.jetbrains.compose.resources.stringResource

// What an updated item's diff says (#443): a row per field, "Most reps 12 → 15", and a field the update
// leaves out as "cleared", marked with the warning glyph so it reads with a shape and not only words.

/** One updated item's fields, or a line saying it is replaced with an identical definition. */
@Composable
internal fun DiffRows(
    changes: List<FieldChange>,
    units: UnitSystem,
) {
    val colors = KettleTheme.colors
    Column(
        Modifier.padding(top = Spacing.one, bottom = Spacing.one),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        for (change in changes) DiffRow(change, units)
        // Merge classifies by id, so re-importing your own export lands every item here, unchanged.
        if (changes.isEmpty()) {
            Text(
                stringResource(Res.string.import_diff_sameValues),
                style = KettleType.small,
                color = colors.textSecondary,
            )
        }
    }
}

/** "Target weight  35 lb → cleared", read as "Target weight: was 35 lb, now cleared". */
@Composable
private fun DiffRow(
    change: FieldChange,
    units: UnitSystem,
) {
    val colors = KettleTheme.colors
    val label = labelText(change.label)
    val was = valueText(change.from, units)
    val cleared = change.clears
    val clearedWord = stringResource(Res.string.import_diff_cleared)
    // "cleared" where a value goes; a list that goes keeps its — on screen, the warning mark saying
    // the rest. TalkBack can't hear the mark, so it hears "cleared" for both.
    val now =
        when (change.to) {
            DiffValue.Unset -> clearedWord
            else -> valueText(change.to, units)
        }
    val spoken = if (cleared) clearedWord else now
    val description = stringResource(Res.string.import_diff_rowAccessibility, label, spoken, was)
    DiffRowLayout(
        Modifier.clearAndSetSemantics { contentDescription = description },
        label = { Text(label, it, style = KettleType.small, color = colors.textSecondary) },
    ) {
        Text("$was → $now", Modifier.weight(1f, fill = false), style = KettleType.small, color = colors.text)
        if (cleared) TypeIcon(Res.drawable.icon_warning, KettleType.small, colors.accentText)
    }
}

/**
 * A diff row's two columns: the label at the start, the value at the end. The value takes the width
 * it needs up to [VALUE_SHARE] of the row and wraps past it; the label takes the rest. With the value
 * unbounded, a long one (notes, a workout's exercises, a hand-written equipment list) measured first
 * and left the label no width at all, one letter a line. A short row reads as it always has.
 */
@Composable
internal fun DiffRowLayout(
    modifier: Modifier,
    label: @Composable (Modifier) -> Unit,
    value: @Composable RowScope.() -> Unit,
) {
    BoxWithConstraints(modifier) {
        val valueMax = if (constraints.hasBoundedWidth) maxWidth * VALUE_SHARE else Dp.Unspecified
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.one),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            label(Modifier.weight(1f))
            Row(
                Modifier.widthIn(max = valueMax),
                horizontalArrangement = Arrangement.spacedBy(Spacing.one),
                verticalAlignment = Alignment.CenterVertically,
                content = value,
            )
        }
    }
}

private const val VALUE_SHARE = 0.6f

// Over detekt's complexity by its branch count alone: one flat string per label, nothing to simplify.
@Suppress("CyclomaticComplexMethod")
@Composable
internal fun labelText(label: DiffLabel): String =
    stringResource(
        when (label) {
            DiffLabel.Name -> Res.string.common_name
            DiffLabel.Type -> Res.string.import_diff_type
            DiffLabel.Notes -> Res.string.import_diff_notes
            DiffLabel.Next -> Res.string.import_diff_next
            DiffLabel.EquipmentRemoved -> Res.string.import_diff_equipmentRemoved
            DiffLabel.EquipmentAdded -> Res.string.import_diff_equipmentAdded
            DiffLabel.Blocks -> Res.string.import_diff_blocks
            DiffLabel.Exercises -> Res.string.import_diff_exercises
            DiffLabel.Weeks -> Res.string.import_diff_weeks
            DiffLabel.WeeksEdited -> Res.string.import_diff_weeksChanged
            DiffLabel.BlocksEdited -> Res.string.import_diff_blocksEdited
            DiffLabel.WeeksAdded -> Res.string.import_diff_weeksAdded
            DiffLabel.WeeksRemoved -> Res.string.import_diff_weeksRemoved
            DiffLabel.WeeksLosing -> Res.string.import_diff_weeksLosing
            is DiffLabel.Field -> label.name.label
        },
    )

@Composable
internal fun valueText(
    value: DiffValue,
    units: UnitSystem,
): String =
    when (value) {
        DiffValue.Unset -> stringResource(Res.string.import_diff_unset)
        is DiffValue.Text -> value.text
        is DiffValue.Type -> stringResource(value.type.label)
        is DiffValue.Measured -> measuredText(value.number, value.unit, units)
        is DiffValue.Items -> equipmentListText(value.items)
    }

/**
 * A value with its unit, as the rest of the app writes one ("90 s", "5 min", "400 m"), not with a
 * field label's suffix: the locale decides the spacing, and ja writes 90秒 with no space before it.
 */
@Composable
internal fun measuredText(
    number: String,
    unit: FieldUnit,
    units: UnitSystem,
): String =
    when (unit) {
        FieldUnit.Weight -> stringResource(Res.string.format_weight, unitSuffix(unit, units).orEmpty(), number)
        FieldUnit.Seconds -> stringResource(Res.string.format_seconds, number)
        FieldUnit.Minutes -> stringResource(Res.string.format_minutes, number)
        FieldUnit.Metres -> stringResource(Res.string.format_metres, number)
    }
