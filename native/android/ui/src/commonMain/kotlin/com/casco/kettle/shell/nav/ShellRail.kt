package com.casco.kettle.shell.nav

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity

// The rail's place in the shell (#683): [Shell] lays these out from 600dp wide.

/**
 * The rail, live beside pushed screens (#659), which a tap on it closes ([Navigator.select]). A sheet
 * anywhere in the stack, even under a pushed screen, holds its scrim over it, as does the runner: "Open it"
 * on an editor pushes a detail page over the editor's sheet, and a live rail there would offer a tap that
 * closes the editor. Not [TabLayer]'s rule, which a pushed screen alone covers.
 */
@Composable
internal fun ShellRail(
    navigator: Navigator,
    modifier: Modifier,
) {
    val covered = navigator.runnerShown || navigator.sheets.any { it.destination.presentation == Presentation.Sheet }
    Inert(covered) { TabRail(navigator.tab, navigator::select, modifier) }
}

/**
 * [content] over the window less the rail's [railWidth] (px) at its start, as the tab's own column is. With no rail
 * it has the whole window, and clears the sides itself, so its background covers the sheet to the edge.
 */
@Composable
internal fun BesideRail(
    railWidth: Int,
    content: @Composable () -> Unit,
) {
    val start = if (railWidth > 0) Modifier.clearOfSides(WindowInsetsSides.Start) else Modifier
    Row(Modifier.fillMaxSize().then(start)) {
        Spacer(Modifier.width(with(LocalDensity.current) { railWidth.toDp() }))
        Box(Modifier.weight(1f).fillMaxHeight()) { content() }
    }
}
