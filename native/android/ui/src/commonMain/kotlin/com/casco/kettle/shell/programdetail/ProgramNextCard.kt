package com.casco.kettle.shell.programdetail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.ProgramPosition
import com.casco.kettle.domain.ProgramWeek
import com.casco.kettle.domain.rotation
import com.casco.kettle.shell.home.weekLabel
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.shell.theme.card
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.programDetail_nextSlot
import com.casco.kettle.ui.res.programDetail_preview
import com.casco.kettle.ui.res.programDetail_restDay
import com.casco.kettle.ui.res.programDetail_start
import org.jetbrains.compose.resources.stringResource

/**
 * The program's next slot (#437), the one Today would show for it: "Next · Week 3 · Wednesday", its
 * workout, its note to two lines, then Start and the preview, which carries the note in full. A rest
 * slot says so and offers neither, having nothing to run or preview.
 */
@Composable
internal fun NextCard(
    position: ProgramPosition,
    slot: SlotActions,
) {
    val colors = KettleTheme.colors
    val next = rotation(position.program)[position.index]
    Column(
        Modifier.fillMaxWidth().card().padding(Spacing.three),
        verticalArrangement = Arrangement.spacedBy(Spacing.two),
    ) {
        Text(
            stringResource(Res.string.programDetail_nextSlot, weekLabel(next.week, next.day)),
            style = KettleType.smallMedium,
            color = colors.textSecondary,
        )
        // User data, verbatim.
        Text(
            when (next) {
                is ProgramWeek.Training -> slot.workoutName(next)
                is ProgramWeek.RestDay -> stringResource(Res.string.programDetail_restDay)
            },
            style = KettleType.heading,
            color = colors.text,
        )
        next.notes?.takeIf { it.isNotBlank() }?.let {
            Text(
                it,
                style = KettleType.small,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (next is ProgramWeek.Training) {
            HalvesOrStacked {
                CardButton(stringResource(Res.string.programDetail_start), filled = true) { slot.run(next) }
                CardButton(stringResource(Res.string.programDetail_preview), filled = false) { slot.preview(next) }
            }
        }
    }
}

/**
 * Two equal halves side by side while each one's words fit its half on one line, and stacked full width
 * once either doesn't (#718): at large text on a small phone, halves broke "Preview" mid-word. A flow row
 * didn't do it, since it fits a line by its items' longest words and then splits the line equally anyway.
 */
@Composable
private fun HalvesOrStacked(content: @Composable () -> Unit) {
    val gap = Spacing.two
    Layout(content) { measurables, constraints ->
        val gapPx = gap.roundToPx()
        val count = measurables.size.coerceAtLeast(1)
        // With no width to halve (an intrinsic query, a wrap-content parent), stacked at their own widths.
        val bounded = constraints.hasBoundedWidth
        val half = if (bounded) (constraints.maxWidth - gapPx * (count - 1)) / count else 0
        val side = bounded && measurables.all { it.maxIntrinsicWidth(constraints.maxHeight) <= half }
        val placeables =
            measurables.map {
                when {
                    side -> it.measure(constraints.copy(minWidth = half, maxWidth = half))
                    bounded -> it.measure(constraints.copy(minWidth = constraints.maxWidth))
                    else -> it.measure(constraints.copy(minWidth = 0))
                }
            }
        val width = if (bounded) constraints.maxWidth else placeables.maxOfOrNull { it.width } ?: 0
        val height =
            if (side) {
                placeables.maxOfOrNull { it.height } ?: 0
            } else {
                placeables.sumOf { it.height } + gapPx * (placeables.size - 1).coerceAtLeast(0)
            }
        layout(width, height.coerceIn(constraints.minHeight, constraints.maxHeight)) {
            var x = 0
            var y = 0
            placeables.forEach {
                it.placeRelative(x, y)
                if (side) x += it.width + gapPx else y += it.height + gapPx
            }
        }
    }
}

/** Start filled in the accent, the preview outlined, each named by its words. */
@Composable
private fun CardButton(
    label: String,
    filled: Boolean,
    onClick: () -> Unit,
) {
    val colors = KettleTheme.colors
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clip(ButtonShape)
            .then(
                if (filled) {
                    Modifier.background(
                        colors.accent,
                    )
                } else {
                    Modifier.border(1.dp, colors.textSecondary, ButtonShape)
                },
            ).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.two, vertical = Spacing.one),
        contentAlignment = Alignment.Center,
    ) {
        // The heading's size, as the board draws it; white on the accent is 4.99:1 (theme-notes.md).
        Text(
            label,
            style = KettleType.heading,
            color = if (filled) colors.onAccent else colors.text,
            textAlign = TextAlign.Center,
        )
    }
}

private val ButtonShape = RoundedCornerShape(14.dp)
