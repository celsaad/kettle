package com.casco.kettle.shell.runner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.EndRow
import com.casco.kettle.domain.EndUnit
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.ui.i18n.pluralText
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.session_end_body
import com.casco.kettle.ui.res.session_end_done
import com.casco.kettle.ui.res.session_end_intervals
import com.casco.kettle.ui.res.session_end_intervals_zero
import com.casco.kettle.ui.res.session_end_keepGoing
import com.casco.kettle.ui.res.session_end_minutes
import com.casco.kettle.ui.res.session_end_minutes_zero
import com.casco.kettle.ui.res.session_end_notStarted
import com.casco.kettle.ui.res.session_end_rounds
import com.casco.kettle.ui.res.session_end_rounds_zero
import com.casco.kettle.ui.res.session_end_saveAndEnd
import com.casco.kettle.ui.res.session_end_sets
import com.casco.kettle.ui.res.session_end_sets_zero
import com.casco.kettle.ui.res.session_end_title
import org.jetbrains.compose.resources.stringResource

/**
 * End early (#417), as the canvas draws it: a sheet saying what's saved, each exercise's progress in its
 * own unit ([EndRow]), "Keep going" the main action and "Save and end" the quiet one, so the wide button
 * a hand lands on keeps the session. No one total heads the rows, as the canvas's "5 of 12 sets" does: a
 * workout mixing sets, rounds and minutes has no unit to sum them in.
 *
 * The rows are a summary to read, not peers to act on, so they're a compact table between two hairlines
 * rather than [com.casco.kettle.shell.list.ListRow]s, which would make a long workout's sheet a scroll.
 */
@Composable
internal fun EndSheet(
    rows: List<EndRow>,
    onKeepGoing: () -> Unit,
    onEnd: () -> Unit,
) {
    val title = stringResource(Res.string.session_end_title)
    // The backdrop still closes it, but unnamed: Keep going below is the same way out, and a reader
    // would otherwise meet two controls of one name.
    OverlaySheet(null, onKeepGoing, title, scrolls = true) {
        Column {
            Text(title, Modifier.semantics { heading() }, style = KettleType.heading, color = runnerColors.text)
            Text(
                stringResource(Res.string.session_end_body),
                Modifier.padding(top = Spacing.one),
                style = KettleType.small,
                color = runnerColors.textSecondary,
            )
        }
        if (rows.isNotEmpty()) {
            Column {
                RunnerHairline()
                Column(
                    Modifier
                        .heightIn(
                            max = ROWS_MAX_HEIGHT,
                        ).verticalScroll(rememberScrollState())
                        .padding(vertical = Spacing.one),
                ) {
                    rows.forEach { ProgressRow(it) }
                }
                RunnerHairline()
            }
        }
        PrimaryButton(stringResource(Res.string.session_end_keepGoing), onKeepGoing, Modifier.fillMaxWidth())
        OutlineButton(
            stringResource(Res.string.session_end_saveAndEnd),
            onEnd,
            Modifier.fillMaxWidth(),
            look = ButtonLook.Compact,
        )
    }
}

/** One exercise: its name, verbatim, and how far it got. Read as one line. */
@Composable
private fun ProgressRow(row: EndRow) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = Spacing.one).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(Spacing.two),
    ) {
        Text(row.name, Modifier.weight(1f), style = KettleType.small, color = runnerColors.text)
        Text(progressText(row), style = KettleType.small, color = runnerColors.textSecondary)
    }
}

@Composable
private fun progressText(row: EndRow): String {
    val counted = counted(row.unit)
    return when {
        row.done == 0 -> stringResource(Res.string.session_end_notStarted)
        counted == null -> stringResource(Res.string.session_end_done)
        else -> pluralText(counted.first, counted.second, row.total, "${row.done}")
    }
}

/** A counted unit's plural and its `_zero`; null for [EndUnit.ONCE], which is done or not started. */
private fun counted(unit: EndUnit): Counted? =
    when (unit) {
        EndUnit.ONCE -> null
        EndUnit.SETS -> Res.plurals.session_end_sets to Res.string.session_end_sets_zero
        EndUnit.ROUNDS -> Res.plurals.session_end_rounds to Res.string.session_end_rounds_zero
        EndUnit.MINUTES -> Res.plurals.session_end_minutes to Res.string.session_end_minutes_zero
        EndUnit.INTERVALS -> Res.plurals.session_end_intervals to Res.string.session_end_intervals_zero
    }

private val ROWS_MAX_HEIGHT = 240.dp
