package com.casco.kettle.shell.list

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.Spacing
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

// A list of peers is rows, not cards. These used to be cards: a filled surface with a border and a
// radius, one per item. A card is for one privileged object, and twenty-six bordered boxes down a
// screen is twenty-six frames competing with the names inside them, while the fill bought nothing,
// since nothing sits behind a row that it needs lifting off. So: no fill, no border, a hairline between
// neighbours, and no horizontal padding: the card's padding sat on top of the screen's, insetting
// every name past the title and search above it. The metrics are shared rather than retyped per screen,
// since sibling lists that look subtly unlike each other read as a bug, not a distinction. RN's
// RN's list row held this until its last list went native (#245).

/** For a row that can't be a [ListRow]: share these rather than retyping them. */
val ListRowMinHeight = 56.dp
val ListRowVerticalPadding = Spacing.two + 2.dp

/**
 * One row of a list. `heightIn(min =)`, never a fixed height, so it grows with the reader's text size,
 * and no horizontal padding, so it lines up with the screen's own inset.
 */
@Composable
fun ListRow(content: @Composable RowScope.() -> Unit) =
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = ListRowMinHeight)
            .padding(vertical = ListRowVerticalPadding),
        horizontalArrangement = Arrangement.spacedBy(Spacing.two),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )

/** The hairline between two rows. Decorative geometry, so a fixed height is right. */
@Composable
fun ListRowSeparator(modifier: Modifier = Modifier) =
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(KettleTheme.colors.border),
    )

/** The hairline that ends a list's header and starts the list, carrying the gap above it. */
@Composable
fun ListHeaderRule() = ListRowSeparator(Modifier.padding(top = Spacing.three))

/**
 * The row whose detail Library's pane shows (#686), drawn and announced as selected: [fill], which is
 * `backgroundSelected`, behind it, run out under the list's side padding so the row's words keep their
 * column, and `selected` for TalkBack. Only that row says so, since "not selected" on every other would
 * be noise. Drawn rather than padded, so nothing moves as the selection does. The fill is the search
 * field's: `theme-notes.md` measures `textSecondary` on it, and `text` is darker still.
 */
fun Modifier.selectedRow(
    selected: Boolean,
    fill: Color,
): Modifier =
    if (!selected) {
        this
    } else {
        semantics { this.selected = true }.drawBehind {
            val out = Spacing.three.toPx()
            drawRect(fill, Offset(-out, 0f), Size(size.width + 2 * out, size.height))
        }
    }

/**
 * Scrolls [listState] to the open row (#686), the item [indexOf] finds, when it isn't on screen: once
 * per row opened, [shown], as the pane appears beside the list or a row opens into it. Keyed on the row
 * and not on where it sits, so a search or a filter that moves it doesn't pull the list away from the
 * field being typed in. Waits for the row to be in the list, which a fresh composition may not be yet.
 */
@Composable
fun ScrollsIntoView(
    listState: LazyListState,
    shown: String?,
    indexOf: () -> Int?,
) {
    val latest by rememberUpdatedState(indexOf)
    LaunchedEffect(listState, shown) {
        if (shown == null) return@LaunchedEffect
        val index = snapshotFlow { latest() }.filterNotNull().first()
        if (listState.layoutInfo.visibleItemsInfo.none { it.index == index }) listState.animateScrollToItem(index)
    }
}
