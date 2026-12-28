package com.casco.kettle.shell.history

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.HistorySessionView
import com.casco.kettle.domain.SessionParams
import com.casco.kettle.domain.StartAgain
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.shell.i18n.formatMonthDay
import com.casco.kettle.shell.i18n.formatShortWeekday
import com.casco.kettle.shell.list.ListRowMinHeight
import com.casco.kettle.shell.list.ListRowVerticalPadding
import com.casco.kettle.shell.list.TextAction
import com.casco.kettle.shell.theme.Chevron
import com.casco.kettle.shell.theme.InkBadge
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.shell.theme.rememberWidestText
import com.casco.kettle.ui.i18n.pluralText
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.common_delete
import com.casco.kettle.ui.res.common_deleteFailed
import com.casco.kettle.ui.res.common_export
import com.casco.kettle.ui.res.format_minutes
import com.casco.kettle.ui.res.format_round
import com.casco.kettle.ui.res.format_round_zero
import com.casco.kettle.ui.res.format_set
import com.casco.kettle.ui.res.format_set_zero
import com.casco.kettle.ui.res.history_edit
import com.casco.kettle.ui.res.history_hideExercises
import com.casco.kettle.ui.res.history_prBadge
import com.casco.kettle.ui.res.history_showExercises
import com.casco.kettle.ui.res.history_startAgain
import com.casco.kettle.ui.res.history_startAgainGone
import com.casco.kettle.ui.res.history_topEntry
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.stringResource

/**
 * One session: a row, not a card, that expands in place. It can't be a `ListRow`, since the detail
 * unfolds under the pressable part, so it shares `ListRow`'s metrics instead. No rule above the detail:
 * between rows divided by hairlines, one inside an open row would read as two sessions.
 *
 * The pressable part takes its name from its own text; expand and collapse are what TalkBack can't
 * infer from the chevron, which is decoration.
 *
 * As the board draws it (#414): the day and its weekday, the name with a PR badge when [recordIndex] gives
 * the place of the entry that set one, the minutes and sets, and one entry's result: that record's, else the
 * first logged, so the line shows what earned the badge.
 */
@Composable
internal fun SessionRow(
    row: HistorySessionView,
    name: String,
    state: RowState,
    recordIndex: Int?,
    actions: RowActions,
) {
    val colors = KettleTheme.colors
    val expanded = state.expanded
    Column(Modifier.padding(vertical = ListRowVerticalPadding)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = ListRowMinHeight)
                // What a double-tap does, which the row's own words (what it is) don't say; expand and
                // collapse carry the state.
                .clickable(
                    role = Role.Button,
                    onClickLabel =
                        stringResource(
                            if (expanded) Res.string.history_hideExercises else Res.string.history_showExercises,
                        ),
                    onClick = actions.toggle,
                ).semantics {
                    if (expanded) {
                        collapse {
                            true.also { actions.toggle() }
                        }
                    } else {
                        expand { true.also { actions.toggle() } }
                    }
                },
            horizontalArrangement = Arrangement.spacedBy(Spacing.two + 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DayColumn(row, state.dayWidth)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.two),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(name, Modifier.weight(1f, fill = false), style = KettleType.rowTitle, color = colors.text)
                    if (recordIndex != null) PrBadge()
                }
                Text(details(row), style = KettleType.small, color = colors.textSecondary)
                topEntry(row, recordIndex, state.units)?.let { Text(it, style = KettleType.small, color = colors.text) }
            }
            // Down while shut and up while open, as #414 drew it: the row opens in place rather than going
            // anywhere, which a › would promise. So the ⌄ is drawn either way and turned over while open.
            Chevron(Modifier.rotate(if (expanded) HALF_TURN else 0f), expanded = true)
        }
        if (expanded) Detail(row, state.failure, state.units, actions)
    }
}

/**
 * Whether a row is open, why its delete was refused, if it was, the units its loads read in, and the
 * day column's width, one for every row: the screen's state for it.
 */
internal data class RowState(
    val expanded: Boolean,
    val failure: String?,
    val units: UnitSystem,
    val dayWidth: Dp,
)

/**
 * As wide as the widest short weekday or day of the month at the reader's text size, and never under the
 * board's 38dp: a fixed 38dp broke "qua." mid-word at 200% (#480), and one width for every row keeps the
 * names lined up down the list, where each row sizing itself would stagger them. The screen works it out
 * once and hands it to every row: per row, it built seven ICU formatters for each row scrolled in.
 */
@Composable
internal fun dayColumnWidth(): Dp {
    val locale = LocalConfiguration.current.locales[0]
    // Any seven consecutive days are the seven weekdays.
    val weekdays =
        remember(locale) {
            val anyDay = LocalDate.fromEpochDays(0)
            (0 until DAYS_IN_WEEK).map { formatShortWeekday(anyDay.plus(it, DateTimeUnit.DAY), locale) }
        }
    // Every day of the month, since a proportional face's "28" can be wider than its "30".
    val widestDay = rememberWidestText(DAYS_OF_MONTH, KettleType.heading)
    return maxOf(DAY_COLUMN_MIN, rememberWidestText(weekdays, KettleType.small), widestDay)
}

/** The day of the month over its short weekday, the column a row's words line up beside. */
@Composable
private fun DayColumn(
    row: HistorySessionView,
    width: Dp,
) = Column(Modifier.width(width), horizontalAlignment = Alignment.CenterHorizontally) {
    val locale = LocalConfiguration.current.locales[0]
    Text(
        row.day
            ?.day
            ?.toString()
            .orEmpty(),
        style = KettleType.heading,
        color = KettleTheme.colors.text,
    )
    Text(
        row.day?.let { formatShortWeekday(it, locale) }.orEmpty(),
        style = KettleType.small,
        color = KettleTheme.colors.textSecondary,
    )
}

/** The record's entry, else the first, as "Squat · 3 × 5 · 60 kg". The name is the user's, verbatim. */
@Composable
private fun topEntry(
    row: HistorySessionView,
    recordIndex: Int?,
    units: UnitSystem,
): String? {
    val entry = row.entries.firstOrNull { it.index == recordIndex } ?: row.entries.firstOrNull() ?: return null
    return stringResource(
        Res.string.history_topEntry,
        entry.exerciseName,
        entryResultText(entry.result, units),
    )
}

/** The PR mark on a row's name line: the page's colour on ink, as the board draws it ([InkBadge]). */
@Composable
private fun PrBadge() {
    val colors = KettleTheme.colors
    InkBadge(stringResource(Res.string.history_prBadge), colors.text, colors.background)
}

/**
 * The date the delete's confirm names a session by, "Jul 29" or "29 de jul.", in the locale's own form,
 * as every other date in the app (#493). Blank where `started_at` isn't an instant.
 */
@Composable
internal fun sessionDate(row: HistorySessionView): String {
    val locale = LocalConfiguration.current.locales[0]
    return row.day?.let { formatMonthDay(it, locale) }.orEmpty()
}

@Composable
private fun details(row: HistorySessionView): String =
    listOfNotNull(
        stringResource(Res.string.format_minutes, row.minutes),
        if (row.inRounds) {
            pluralText(Res.plurals.format_round, Res.string.format_round_zero, row.sets)
        } else {
            pluralText(Res.plurals.format_set, Res.string.format_set_zero, row.sets)
        },
    ).joinToString(" · ")

@Composable
private fun Detail(
    row: HistorySessionView,
    failure: String?,
    units: UnitSystem,
    actions: RowActions,
) {
    val colors = KettleTheme.colors
    Column(Modifier.padding(top = Spacing.two + 4.dp), verticalArrangement = Arrangement.spacedBy(Spacing.one + 4.dp)) {
        for (entry in row.entries) {
            // Both sides are 13sp text, so their first lines line up even when the result wraps.
            // Each side up to half the row and no wider than its text, pushed to the two edges: the
            // result sits flush right as a column, and a long one wraps rather than running off.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                // The name is an identifier, so it ellipsizes rather than squeezing out the result,
                // which is the logged data. The name is the user's and renders verbatim.
                Text(
                    entry.exerciseName,
                    Modifier.weight(1f, fill = false).padding(end = Spacing.two),
                    style = KettleType.small,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    entryResultText(entry.result, units),
                    Modifier.weight(1f, fill = false),
                    style = KettleType.smallMedium,
                    color = colors.text,
                    textAlign = TextAlign.End,
                )
            }
        }
        failure?.let {
            Text(
                stringResource(Res.string.common_deleteFailed, it),
                style = KettleType.small,
                color = colors.accentText,
            )
        }
        // Read as the button's own state (below), so not again here, out of its context.
        if (actions.again == StartAgain.Gone) {
            Text(
                stringResource(Res.string.history_startAgainGone),
                Modifier.clearAndSetSemantics {},
                style = KettleType.small,
                color = colors.textSecondary,
            )
        }
        // Anchored right, the destructive one first and muted: Export keeps the outermost spot, and
        // Delete never reads as the intended action. Start again leads, on the left, being a new
        // session rather than anything done to this one (#281).
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            actions.again?.let { StartAgainAction(it, actions.start) }
            Spacer(Modifier.weight(1f))
            // Hidden on the row the runner's service is writing (#295): the next set logged would write it back.
            actions.delete?.let {
                TextAction(stringResource(Res.string.common_delete), KettleType.small, colors.textSecondary, it)
            }
            // Hidden rather than disabled while a session runs: the runner owns that file and writes
            // through its own copy, so an edit made here would be lost at the next set logged.
            if (row.editable) {
                TextAction(
                    stringResource(Res.string.history_edit),
                    KettleType.small,
                    colors.textSecondary,
                    actions.edit,
                )
            }
            TextAction(stringResource(Res.string.common_export), KettleType.small, colors.accentText, actions.export)
        }
    }
}

/** Start again, or the same words greyed out once its workout is gone, the line above saying why. */
@Composable
private fun StartAgainAction(
    again: StartAgain,
    start: (SessionParams) -> Unit,
) {
    val colors = KettleTheme.colors
    val words = stringResource(Res.string.history_startAgain)
    when (again) {
        is StartAgain.Start -> {
            TextAction(words, KettleType.small, colors.accentText, { start(again.params) })
        }

        // Still a button, saying it can't act and why, as Delete exercise does when it's in use; dimmed,
        // since Delete and Edit beside it are drawn in the same secondary ink and can act.
        StartAgain.Gone -> {
            val reason = stringResource(Res.string.history_startAgainGone)
            Text(
                words,
                Modifier
                    .heightIn(min = 48.dp)
                    .semantics {
                        role = Role.Button
                        disabled()
                        stateDescription = reason
                    }.padding(horizontal = Spacing.two)
                    .wrapContentHeight(Alignment.CenterVertically),
                style = KettleType.small,
                color = colors.textSecondary.copy(alpha = DISABLED_ALPHA),
            )
        }
    }
}

private const val HALF_TURN = 180f

private const val DISABLED_ALPHA = 0.5f

private val DAY_COLUMN_MIN = 38.dp

private const val DAYS_IN_WEEK = 7

private const val LONGEST_MONTH = 31

private val DAYS_OF_MONTH = (1..LONGEST_MONTH).map { "$it" }
