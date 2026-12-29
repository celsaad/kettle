package com.casco.kettle.shell.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * What the runner's field asks of the system bars' icons, held for the shell's theme to read; one per
 * window, provided as [LocalRunnerBars].
 */
@Stable
class RunnerBars {
    var darkIcons by mutableStateOf(false)
}

/** The window's [RunnerBars]; none in a screen's test, where the runner is the only view. */
val LocalRunnerBars = staticCompositionLocalOf<RunnerBars?> { null }

/** Sets the system bars' icons on the window, dark or light. The shell's theme provides it; in a test, nothing. */
val LocalBarIcons = staticCompositionLocalOf<(dark: Boolean) -> Unit> { {} }

/**
 * The bars' icons over the runner's field, which decides them (`RunnerField.darkBarIcons`): over the
 * orange one light icons would measure 2.96:1. Set on the window at once, and handed to [RunnerBars],
 * whose change recomposes the shell's theme to the same value; once the runner closes, the shell's theme
 * sets its own icons back. Cleared as it leaves, so the next session's first frame can't show the last
 * one's orange-field icons over its black count-in.
 */
@Composable
fun RunnerBarIcons(darkIcons: Boolean) {
    val setBarIcons = LocalBarIcons.current
    val runnerBars = LocalRunnerBars.current
    DisposableEffect(runnerBars) { onDispose { runnerBars?.darkIcons = false } }
    SideEffect {
        runnerBars?.darkIcons = darkIcons
        setBarIcons(darkIcons)
    }
}
