package com.casco.kettle.shell.describe

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.casco.kettle.shell.R
import com.casco.kettle.shell.i18n.equipmentText
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType

/**
 * Equipment items as one list in the reader's language (#394): each known item's name, the user's own
 * words as written, joined by the locale's list separator. Library's rows, Import's diff and the
 * label-over-list below all say a list this way.
 */
@Composable
internal fun equipmentListText(items: List<String>): String {
    val separator = stringResource(R.string.format_listSeparator)
    return items.map { equipmentText(it) }.joinToString(separator)
}

/**
 * A quiet [label] over [items] in ink (#394), as the design session settled for Workout preview ("You'll
 * need") and Exercise detail ("Equipment"). Nothing at all for an empty list: an untagged exercise may
 * still need something, so "You'll need: nothing" would be a false answer. One node for TalkBack, so the
 * label and the list are heard together.
 */
@Composable
internal fun EquipmentList(
    label: String,
    items: List<String>,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val colors = KettleTheme.colors
    Column(modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = KettleType.smallMedium, color = colors.textSecondary)
        Text(equipmentListText(items), style = KettleType.default, color = colors.text)
    }
}
