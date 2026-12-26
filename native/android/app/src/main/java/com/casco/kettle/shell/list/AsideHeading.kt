package com.casco.kettle.shell.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing

/**
 * A section's heading with a note at its end ("Runs top to bottom", a week's totals), sitting on a
 * shared baseline. A flow rather than a row (#718): a row measured the note first and left the heading
 * whatever was over, so at 200% text on a small phone "In this workout" broke a letter or two per line.
 * Here the heading keeps the line's slack, and once its longest word and the note can't share a line, the
 * note goes under it instead.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AsideHeading(
    text: String,
    aside: String?,
    modifier: Modifier = Modifier,
) = FlowRow(
    modifier,
    horizontalArrangement = Arrangement.spacedBy(Spacing.two),
    itemVerticalAlignment = Alignment.Bottom,
) {
    Text(text, Modifier.weight(1f).semantics { heading() }, style = KettleType.heading, color = KettleTheme.colors.text)
    aside?.let { Text(it, style = KettleType.small, color = KettleTheme.colors.textSecondary) }
}
