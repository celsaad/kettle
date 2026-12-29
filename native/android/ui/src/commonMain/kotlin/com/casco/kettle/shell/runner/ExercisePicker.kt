package com.casco.kettle.shell.runner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.casco.kettle.domain.Exercise
import com.casco.kettle.domain.rankByName
import com.casco.kettle.shell.list.ListRow
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.shell.theme.TypeIcon
import com.casco.kettle.shell.theme.rememberWidestText
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.common_cancel
import com.casco.kettle.ui.res.icon_search
import com.casco.kettle.ui.res.session_adhoc_noMatches
import com.casco.kettle.ui.res.session_adhoc_pickerBody
import com.casco.kettle.ui.res.session_adhoc_pickerTitle
import com.casco.kettle.ui.res.session_adhoc_search
import org.jetbrains.compose.resources.stringResource

/**
 * The add picker (§3.5); the swap's is a sheet of its own ([SwapSheet], #417). Search shows above eight
 * candidates and matches anywhere, ignoring case and accents.
 */
@Composable
internal fun ExercisePicker(
    candidates: List<Exercise>,
    onCancel: () -> Unit,
    onSelect: (Exercise) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(candidates, query) { rankByName(candidates, query) { it.name } }
    val title = stringResource(Res.string.session_adhoc_pickerTitle)
    OverlaySheet(stringResource(Res.string.common_cancel), onCancel, title) {
        Kicker(title, Modifier.align(Alignment.CenterHorizontally))
        Text(
            stringResource(Res.string.session_adhoc_pickerBody),
            Modifier.fillMaxWidth(),
            style = KettleType.small,
            color = runnerColors.textSecondary,
            textAlign = TextAlign.Center,
        )
        if (candidates.size > SEARCH_THRESHOLD) PickerSearch(query) { query = it }
        PickerOptions(shown, query, onSelect)
        OutlineButton(
            stringResource(Res.string.common_cancel),
            onCancel,
            Modifier.fillMaxWidth(),
            style = QuietStyle,
            look = ButtonLook.Compact,
        )
    }
}

/**
 * The candidates as rows with hairlines between, as every list of peers in the app is (AGENTS.md):
 * RN's picker drew each as a card, which the native one doesn't copy. [ListRow]'s metrics, with the
 * runner's own hairline, since it's dark whatever the scheme. Capped so a long library scrolls above
 * Cancel.
 */
@Composable
private fun PickerOptions(
    shown: List<Exercise>,
    query: String,
    onSelect: (Exercise) -> Unit,
) {
    LazyColumn(Modifier.heightIn(max = 320.dp)) {
        if (shown.isEmpty()) item { NoMatches(query) }
        itemsIndexed(shown, key = { _, exercise -> exercise.id }) { index, exercise ->
            PickerRow(exercise.name, first = index == 0, onClick = { onSelect(exercise) })
        }
    }
}

/** "No exercise matches …", where search leaves a picker empty. */
@Composable
internal fun NoMatches(query: String) {
    Text(
        stringResource(Res.string.session_adhoc_noMatches, query.trim()),
        Modifier.fillMaxWidth().padding(vertical = Spacing.three),
        style = KettleType.small,
        color = runnerColors.textSecondary,
        textAlign = TextAlign.Center,
    )
}

/**
 * The runner's own hairline, since its sheets are dark whatever the scheme: between a picker's rows, and
 * above and below End early's table.
 */
@Composable
internal fun RunnerHairline() = Box(Modifier.fillMaxWidth().height(1.dp).background(runnerColors.border))

@Composable
internal fun PickerSearch(
    query: String,
    onChange: (String) -> Unit,
) {
    val label = stringResource(Res.string.session_adhoc_search)
    val textStyle = KettleType.default.copy(fontSize = SEARCH_TEXT)
    BasicTextField(
        query,
        onChange,
        Modifier
            .fillMaxWidth()
            .heightIn(min = MinTarget)
            // Filled with no edge, as the board draws it (#479): a key's face read as a button.
            .clip(SearchShape)
            .background(runnerColors.field)
            .semantics { contentDescription = label }
            .padding(horizontal = CARD_PAD),
        singleLine = true,
        textStyle = textStyle.copy(color = runnerColors.text),
        cursorBrush = SolidColor(runnerColors.accent),
        decorationBox = { field ->
            Row(
                Modifier.heightIn(min = MinTarget),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.two),
            ) {
                // Decorative: the field is named by its description, and the icon says nothing more.
                TypeIcon(Res.drawable.icon_search, KettleType.default, runnerColors.textSecondary)
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text(label, style = textStyle, color = runnerColors.textSecondary)
                    field()
                }
            }
        },
    )
}

private const val SEARCH_THRESHOLD = 8
private val SEARCH_TEXT = 14.sp
private val SearchShape = RoundedCornerShape(14.dp)

/**
 * A picker's row: the hairline above it but on the [first], then the name, and [detail] to its right
 * when there is one. The add picker's and the swap sheet's, so the two lists can't drift apart.
 */
@Composable
internal fun PickerRow(
    name: String,
    first: Boolean,
    detail: String? = null,
    onClick: () -> Unit,
) {
    if (!first) RunnerHairline()
    BoxWithConstraints(Modifier.clickable(role = Role.Button, onClick = onClick)) {
        // The plan gets what the name leaves, the name keeping its own width up to two thirds of the
        // row: unbounded, the plan took the width it asked for and squeezed the name to a letter a line
        // at 200% text (#469). Two thirds, since a name is one long word ("Bodyweight") where the plan
        // wraps between words; and from the name's own width, so a short name leaves the plan its line.
        val nameWidth = rememberWidestText(listOf(name), KettleType.rowTitle)
        val planMax = maxWidth - Spacing.two - minOf(nameWidth, maxWidth * NAME_MAX_SHARE)
        ListRow {
            Text(name, Modifier.weight(1f), style = KettleType.rowTitle, color = runnerColors.text)
            if (detail != null) {
                Text(
                    detail,
                    Modifier.widthIn(max = planMax),
                    style = KettleType.small,
                    color = runnerColors.textSecondary,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

/** The most of a row a name keeps before its plan, which wraps between words where a name can't. */
private const val NAME_MAX_SHARE = 2f / 3f
