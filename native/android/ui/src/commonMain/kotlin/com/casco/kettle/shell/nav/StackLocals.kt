package com.casco.kettle.shell.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf

// What a stacked screen can read of its place on the stack. The shell provides them (`StackedScreens`).

/**
 * How many times the stacked screen this is read in has shown again after something covered it: a sheet,
 * a screen pushed over it, or the runner (#377). Before #377 each of those composed a pushed screen
 * afresh as it showed again, and before #569 a sheet under a sheet; a screen that reads something once
 * keys that read on this instead.
 *
 * Every stacked screen provides it (`StackedScreens`). On a tab and in the runner it stays 0: a tab was
 * never composed afresh as it showed again.
 */
val LocalUncovered = compositionLocalOf { 0 }

/**
 * Whether the screen this is read in can be reached now (#569): false while something covers it, a
 * sheet, a pushed screen, the runner or a share that arrived over it, or while it leaves. A covered
 * screen stays composed, so whatever opens a window of its own, a dialog, shows only while this is true:
 * the window would otherwise float over what covers it, live. The state that opened it is kept, so it
 * shows again when its screen does. True outside the shell.
 */
val LocalReachable = compositionLocalOf { true }

/**
 * The opening the screen this is read in was composed for (#569), which [Navigator.close] takes, so a
 * screen closes itself and not whatever is on top by then. Null outside the stack.
 */
val LocalStackEntry = staticCompositionLocalOf<StackEntry?> { null }

/**
 * What closes the screen this is read in: its own opening ([Navigator.close]), not whatever is on top
 * when a write lands. Outside the stack, back.
 */
@Composable
fun rememberCloseThis(): () -> Unit {
    val navigator = LocalNavigator.current
    val entry = LocalStackEntry.current
    return remember(navigator, entry) {
        {
            if (entry != null) navigator.close(entry.id) else navigator.back()
        }
    }
}
