package com.casco.kettle.shell.nav

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.jvm.JvmInline

/**
 * Which layer draws each stacked screen at one moment (#569): the pushed screens under the sheet's frame
 * and over it, the sheet in the frame, the top of [pane] in Library's pane ([paneTop], #686), and the rest,
 * [covered], composed out of sight. What the pane takes is no pushed screen, and nor is one leaving it
 * ([left]), which empties the pane rather than sliding off over the list.
 */
internal class StackLayers(
    entries: List<StackEntry>,
    playing: Motion?,
    /** Library's pane and what it takes of [entries], or null where there is no pane. */
    val pane: List<StackEntry>? = null,
    left: PaneMemory? = null,
) {
    private val inPane = pane.orEmpty()
    val paneTop = inPane.lastOrNull()

    val shown = shownBy(entries)

    /**
     * The sheet in the frame: the top, or the one under a pushed screen a link opened over it, which stays
     * there so that screen slides off it and a predictive back uncovers it, as over a tab.
     */
    private val under = sheetUnderPushed(entries)
    val framed = shown.sheet ?: under

    private val pushed =
        listOfNotNull(
            shown.beneath,
            shown.pushed,
            playing?.leavingPushed?.takeIf { left == null || it !in left },
        ).filter { it !in inPane }

    /**
     * Over the frame, only what is above the sheet in it: the pushed screen on top of a sheet a link
     * opened it over, and one leaving from above a framed sheet. A pushed screen under the sheet showing
     * (Settings under Support) stays under the frame, where the sheet takes the touches. A pushed screen
     * leaves with a sheet framed only from above it: back off one over a sheet (PushOut), or a move off
     * one over a framed sheet; no move from a sheet leaves the pushed screen under it.
     */
    private val overFrame =
        setOfNotNull(
            shown.pushed.takeIf { under != null },
            playing?.leavingPushed.takeIf { framed != null },
        )

    val pushedUnderFrame = pushed.filter { it !in overFrame }
    val pushedOverFrame = pushed.filter { it in overFrame }

    /** Every stacked screen some layer draws, those leaving included. */
    val drawn = pushed + listOfNotNull(framed, playing?.leavingSheet, paneTop)

    /** The stacked screens no layer draws. */
    val covered = entries.filter { it !in drawn }
}

/** Whether a stacked screen can be reached, as [StackedScreens] hands it to its content. */
@JvmInline
internal value class Reach(
    val reachable: Boolean,
)

/**
 * Each stacked screen's content by its opening's id, as movable content (#569): a screen keeps one
 * composition, what it remembers and the holders it keeps, an editor's draft among them, as it moves
 * between the pushed layers, the sheet's frame and [Covered], where each layer's own keyed loop would
 * have composed it afresh. Each provides [LocalUncovered] from its own count, which moves with it.
 *
 * Not snapshot state: [of] makes a screen's content once, the first time it's composed, and [keepOnly]
 * lets go of the screens no layer holds any more.
 */
internal class StackedScreens(
    private val content: State<@Composable (Route) -> Unit>,
) {
    private val made = HashMap<Long, @Composable (Reach) -> Unit>()

    /** [entry]'s screen, given whether it can be reached now: what [LocalUncovered] counts. */
    fun of(entry: StackEntry): @Composable (Reach) -> Unit =
        made.getOrPut(entry.id) {
            movableContentOf { reach: Reach ->
                Uncovering(reach.reachable) {
                    CompositionLocalProvider(
                        LocalReachable provides reach.reachable,
                        LocalStackEntry provides entry,
                    ) { content.value(entry.route) }
                }
            }
        }

    /** Lets go of every screen but those in [ids]. */
    fun keepOnly(ids: Set<Long>) {
        made.keys.retainAll(ids)
    }
}

/** [content] with [LocalUncovered] counting each time it turns [interactive] again. */
@Composable
private fun Uncovering(
    interactive: Boolean,
    content: @Composable () -> Unit,
) {
    var uncovered by remember { mutableIntStateOf(0) }
    val covered = remember { booleanArrayOf(!interactive) }
    LaunchedEffect(interactive) {
        if (interactive && covered[0]) uncovered++
        covered[0] = !interactive
    }
    CompositionLocalProvider(LocalUncovered provides uncovered, content)
}

/**
 * The stacked screens no layer shows (#569): a sheet under a sheet, a sheet under a pushed screen, or a
 * pushed screen deeper than the one under the top. Composed, so each keeps what it holds for back, but
 * neither drawn nor reachable, under everything else.
 */
@Composable
internal fun Covered(
    entries: List<StackEntry>,
    screens: StackedScreens,
) {
    if (entries.isEmpty()) return
    Inert(true, Modifier.fillMaxSize().graphicsLayer { alpha = 0f }) {
        for (entry in entries) key(entry.id) { screens.of(entry)(Reach(reachable = false)) }
    }
}
