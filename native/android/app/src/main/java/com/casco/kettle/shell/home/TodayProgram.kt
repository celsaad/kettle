package com.casco.kettle.shell.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.ProgramPosition
import com.casco.kettle.domain.SlotPlace
import com.casco.kettle.domain.StripSlot
import com.casco.kettle.domain.weekStrip
import com.casco.kettle.shell.theme.Chevron
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.shell.theme.TypeIcon
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.icon_check
import com.casco.kettle.ui.res.today_programWeek
import com.casco.kettle.ui.res.today_strip_earlier
import com.casco.kettle.ui.res.today_strip_label
import com.casco.kettle.ui.res.today_strip_next
import com.casco.kettle.ui.res.today_strip_rest
import com.casco.kettle.ui.res.today_strip_restToday
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// Today's program (#412): the row naming it and the week, and the strip of that week's slots.

/**
 * The program the card's slot is from and its week, "Dumbbell Strength / Week 3 of 4", opening the
 * program. One button, named by its own words; the chevron is decoration.
 */
@Composable
internal fun ProgramRow(
    position: ProgramPosition,
    onOpen: () -> Unit,
) {
    val colors = KettleTheme.colors
    Row(
        Modifier
            .padding(top = Spacing.three)
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onOpen),
        horizontalArrangement = Arrangement.spacedBy(Spacing.two),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            // User data, verbatim.
            Text(position.program.name, style = KettleType.rowLabel, color = colors.text)
            Text(
                stringResource(Res.string.today_programWeek, position.weekCount, position.weekNumber),
                style = KettleType.small,
                color = colors.textSecondary,
            )
        }
        Chevron()
    }
}

/**
 * The week's slots numbered 1–N in file order, seven to a line, and not a control. Position, not
 * completion (#408): a training slot behind the card's gets a check, the card's slot is outlined, rest
 * is drawn in the calm blue throughout. Each slot carries its own name for a screen reader, since the
 * marks are drawn, and the strip says what it is once.
 */
@Composable
internal fun WeekStrip(position: ProgramPosition) {
    val slots = remember(position) { weekStrip(position) }
    val label = stringResource(Res.string.today_strip_label)
    Column(
        Modifier
            .padding(top = Spacing.two)
            .fillMaxWidth()
            .semantics { contentDescription = label },
        verticalArrangement = Arrangement.spacedBy(StripGap),
    ) {
        // Equal widths on every line, so a week of nine reads as seven and two rather than two wide ones.
        val lines = slots.chunked(SLOTS_PER_LINE)
        lines.forEach { line ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(StripGap)) {
                line.forEach { StripCell(it, Modifier.weight(1f)) }
                if (lines.size > 1) repeat(SLOTS_PER_LINE - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun StripCell(
    slot: StripSlot,
    modifier: Modifier,
) {
    val colors = KettleTheme.colors
    val current = slot.place == SlotPlace.Current
    val ink = if (slot.rest) colors.accentCalmText else colors.text
    val name = slot.day?.takeIf { it.isNotEmpty() } ?: slot.number.toString()
    val look = slot.look
    val description = look.label?.let { stringResource(it, name) } ?: name
    Column(
        modifier
            .heightIn(min = 40.dp)
            .then(if (current) Modifier.border(2.dp, ink, StripShape) else Modifier)
            .padding(vertical = 3.dp)
            .clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(slot.number.toString(), style = KettleType.small, color = colors.textSecondary, maxLines = 1)
        StripMark(look.mark, ink)
    }
}

/**
 * How a slot is drawn and what it is called, decided once so the mark and its words can't disagree.
 * "Earlier", never "done": the check is position, not completion (#408).
 */
private enum class SlotLook(
    val mark: SlotMark,
    val label: StringResource?,
) {
    Earlier(SlotMark.Check, Res.string.today_strip_earlier),
    Next(SlotMark.Dot, Res.string.today_strip_next),
    Ahead(SlotMark.None, null),
    Rest(SlotMark.Dash, Res.string.today_strip_rest),
    RestToday(SlotMark.Dash, Res.string.today_strip_restToday),
}

private enum class SlotMark { Check, Dot, Dash, None }

private val StripSlot.look: SlotLook
    get() =
        when {
            rest && place == SlotPlace.Current -> SlotLook.RestToday
            rest -> SlotLook.Rest
            place == SlotPlace.Behind -> SlotLook.Earlier
            place == SlotPlace.Current -> SlotLook.Next
            else -> SlotLook.Ahead
        }

/** Decorative geometry, so a fixed size; the cell's description carries the meaning. */
@Composable
private fun StripMark(
    mark: SlotMark,
    ink: Color,
) {
    val box = Modifier.size(MarkSize)
    when (mark) {
        SlotMark.Check -> {
            TypeIcon(Res.drawable.icon_check, KettleType.default, ink, box)
        }

        SlotMark.Dot -> {
            Box(box, contentAlignment = Alignment.Center) {
                Box(Modifier.size(8.dp).background(ink, CircleShape))
            }
        }

        SlotMark.Dash -> {
            Box(box, contentAlignment = Alignment.Center) {
                Box(Modifier.size(8.dp, 2.dp).background(ink))
            }
        }

        SlotMark.None -> {
            Spacer(box)
        }
    }
}

/** Seven to a line, a week as most people keep one; a longer week wraps. */
private const val SLOTS_PER_LINE = 7
private val StripGap = 4.dp
private val StripShape = RoundedCornerShape(10.dp)
private val MarkSize = 16.dp
