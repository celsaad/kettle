package com.casco.kettle.shell.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.MaxContentWidth
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.library_paneEmpty
import com.casco.kettle.ui.res.library_paneEmptyPrograms
import org.jetbrains.compose.resources.stringResource

/** What Library's pane draws from 840dp (#686): the two details its lists open, and nothing else. */
internal val PaneDestinations = setOf(Destination.ExerciseDetail, Destination.ProgramDetail)

/**
 * What the pane beside Library's list takes of the stack (#686): the unbroken run of Exercise detail and
 * Program detail directly over the Library tab. Anything else breaks the run, and what is above the break
 * covers the panes as it covers any tab: Settings, a sheet, and a detail opened over one. A detail opened
 * from Today or Progress is over another tab, so it is never the pane's. Read whatever the window's width,
 * since narrowing turns the pane's detail back into the pushed screen it is ([paneIn]).
 */
internal fun Navigator.paneEntries(): List<StackEntry> =
    if (tab != Tab.Library) emptyList() else entries.takeWhile { it.route.destination in PaneDestinations }

/**
 * The pane in [group], with the entries it takes, or null where there is none: from 840dp, over Library's
 * Exercises or Programs. Workouts' rows open a sheet, so an empty pane there would promise what no row
 * does; it shows only to hold a detail already open, which a link navigated to over Workouts opens.
 */
internal fun Navigator.paneIn(group: WindowGroup): List<StackEntry>? {
    if (group.width != WidthGroup.Wide || tab != Tab.Library) return null
    val run = paneEntries()
    return run.takeIf { it.isNotEmpty() || tabRoute(Tab.Library).section(Tab.Library) != Section.WORKOUTS }
}

/**
 * A Library row opening [route] (#686). With the pane showing a detail, the new one takes its place
 * ([Navigator.replace]), so back empties the pane rather than stepping back through every row tapped, and
 * a detail-to-detail link's run under it goes too; the row already showing does nothing, rather than
 * opening its detail afresh. Otherwise, and for anything but a detail, a push, as on a phone: the pane
 * then draws what was pushed.
 */
fun Navigator.openInPane(route: Route) {
    val run = paneEntries()
    if (route.destination !in PaneDestinations || run.isEmpty() || run.size < entries.size) return push(route)
    if (run.last().route == route) return
    closeBuried { true }
    replace(route)
}

/**
 * The pane, as Library's lists read it: the route it shows, null when it's empty, and [open], which a row
 * opens its detail with ([openInPane]). Null where there is no pane, and a list then pushes as it does on a
 * phone.
 */
class DetailPane(
    val shown: Route?,
    val open: (Route) -> Unit,
)

/** The pane beside the list this is read in, or null for none ([DetailPane]). */
val LocalDetailPane = compositionLocalOf<DetailPane?> { null }

/**
 * The ids the pane drew, for the one leaving it: a back off the pane's detail empties the pane, where the
 * pushed layer would slide that detail off over the list as well. Not state: [update] runs once a frame
 * has composed, from what that frame drew.
 */
internal class PaneMemory {
    private val ids = HashSet<Long>()

    operator fun contains(entry: StackEntry) = entry.id in ids

    /** [pane] is what the pane draws now; an entry still on the stack but out of it was narrowed off it. */
    fun update(
        entries: List<StackEntry>,
        pane: List<StackEntry>,
        leaving: StackEntry?,
    ) {
        val stacked = entries.mapTo(HashSet()) { it.id }
        ids.retainAll { it !in stacked && it == leaving?.id }
        pane.mapTo(ids) { it.id }
    }
}

/**
 * The pane itself: a hairline, then [top]'s screen under the status bar, its content capped at
 * [MaxContentWidth], reachable when [interactive]. Empty, a quiet line saying what to pick in
 * [section]. The run under [top] stays composed in [Covered], so back down it finds each as it was.
 */
@Composable
internal fun DetailPaneColumn(
    top: StackEntry?,
    interactive: Boolean,
    section: Section?,
    screens: StackedScreens,
    modifier: Modifier = Modifier,
) {
    val colors = KettleTheme.colors
    Row(modifier.fillMaxHeight()) {
        Box(Modifier.fillMaxHeight().width(1.dp).background(colors.border))
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(colors.background)
                .statusBarsPadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            if (top == null) {
                val prompt =
                    if (section ==
                        Section.PROGRAMS
                    ) {
                        Res.string.library_paneEmptyPrograms
                    } else {
                        Res.string.library_paneEmpty
                    }
                Text(
                    stringResource(prompt),
                    Modifier.align(Alignment.Center).padding(horizontal = Spacing.four),
                    style = KettleType.small,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                )
            } else {
                key(top.id) {
                    Inert(!interactive, Modifier.widthIn(max = MaxContentWidth).fillMaxSize()) {
                        screens.of(top)(Reach(interactive))
                    }
                }
            }
        }
    }
}

/**
 * The stack's layers this frame, with Library's pane in [group] (#686): decided here, under every screen's
 * state, so crossing 840dp moves a detail between the pane and the pushed layer without closing it. Once
 * the frame has composed, [screens] lets go of what no layer holds any more, and the pane remembers what
 * it drew ([PaneMemory]).
 */
@Composable
internal fun stackLayersOf(
    navigator: Navigator,
    playing: Motion?,
    group: WindowGroup,
    screens: StackedScreens,
): StackLayers {
    val pane = navigator.paneIn(group)
    val left = remember { PaneMemory() }
    val layers = StackLayers(navigator.entries, playing, pane, left)
    SideEffect {
        // Ids are never reused, so a screen in neither list now is gone for good.
        screens.keepOnly((navigator.entries + layers.drawn).mapTo(HashSet()) { it.id })
        left.update(navigator.entries, pane.orEmpty(), playing?.leavingPushed)
    }
    return layers
}

/**
 * The tab, and Library's pane beside it while there is one ([StackLayers.pane]), drawing its top. The tab
 * keeps its place in the tree with or without the pane, so the list beside it keeps its search, filter and
 * scroll as the window crosses 840dp.
 */
@Composable
internal fun TabAndPane(
    navigator: Navigator,
    layers: StackLayers,
    screens: StackedScreens,
    content: @Composable (Route) -> Unit,
) {
    val pane = layers.pane
    val top = layers.paneTop
    val detailPane = pane?.let { DetailPane(top?.route, navigator::openInPane) }
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxHeight()) {
            CompositionLocalProvider(LocalDetailPane provides detailPane) {
                TabLayer(navigator, bar = !LocalWindowGroup.current.rail, pane.orEmpty(), content)
            }
        }
        if (pane != null) {
            DetailPaneColumn(
                top,
                interactive = top == navigator.entries.lastOrNull() && !navigator.runnerShown,
                navigator.tabRoute(Tab.Library).section(Tab.Library),
                screens,
                Modifier.weight(1f),
            )
        }
    }
}
