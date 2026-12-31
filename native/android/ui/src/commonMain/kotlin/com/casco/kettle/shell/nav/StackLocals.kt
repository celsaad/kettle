package com.casco.kettle.shell.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.Flow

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

/**
 * The pane, as Library's lists read it: the route it shows, null when it's empty, and [open], which a row
 * opens its detail with (`openInPane`). Null where there is no pane, and a list then pushes as it does on a
 * phone.
 */
class DetailPane(
    val shown: Route?,
    val open: (Route) -> Unit,
)

/** The pane beside the list this is read in, or null for none ([DetailPane]). */
val LocalDetailPane = compositionLocalOf<DetailPane?> { null }

/**
 * The system's back, as [BackRow] and the sheet's own controls press it: through whatever is listening, so a
 * screen that asks before it is left asks there too. The app passes its own in. Null outside one: the shell
 * then goes back itself, and a [BackRow] drawn alone in a test does nothing.
 */
val LocalSystemBack = staticCompositionLocalOf<(() -> Unit)?> { null }

/**
 * What the sheet's own controls go back with: through the system, as hardware back goes, so a screen's own
 * back handler hears it first. Where the app passes no system back it is the navigator's, and the sheet is
 * settled here, as the shell's own handler (`SheetBack`) settles it, when the back is held for an answer or
 * dropped: a drag would leave it part way down.
 */
@Composable
internal fun backRequest(
    navigator: Navigator,
    motion: ShellMotion,
): () -> Unit =
    LocalSystemBack.current ?: {
        val before = navigator.entries
        navigator.back()
        if (navigator.entries === before) motion.settleBack()
    }

/**
 * Takes the system's back while it is composed, ahead of whatever composed before it. `swiped` is an iPhone's
 * swipe in from the edge, which leaves a sheet open where a control's back closes it ([EdgeSwipe]); Android's
 * back is one thing however it was made, and never says so. The app passes its own in. Unprovided it throws
 * rather than taking nothing: a back would then leave a running session unasked.
 */
val LocalBackHandler =
    staticCompositionLocalOf<@Composable (onBack: (swiped: Boolean) -> Unit) -> Unit> {
        error("No back handler: the shell provides it")
    }

/**
 * What a swipe in from the screen's edge does to what is stacked, by the platform's own habit (#763).
 */
class EdgeSwipe(
    /** How far a pushed screen follows the finger, as a fraction of its width at the swipe's full progress. */
    val slide: Float,
    /** Whether a sheet follows it and closes. Where it doesn't, the swipe over a sheet does nothing. */
    val closesSheets: Boolean,
) {
    companion object {
        /** Android's predictive back: a hint of where back goes, on a sheet as on a pushed screen. */
        val Predictive = EdgeSwipe(ShellMotion.PREDICTIVE_SLIDE, closesSheets = true)

        /** An iPhone's: the page goes with the finger, uncovering the one under it, and a sheet stays. */
        val FollowsFinger = EdgeSwipe(slide = 1f, closesSheets = false)
    }
}

/** The app's [EdgeSwipe]: Android's unless it passes another. */
val LocalEdgeSwipe = staticCompositionLocalOf { EdgeSwipe.Predictive }

/**
 * Takes the system's back, while enabled, as a gesture that can be followed: what it is given collects how
 * far the finger has gone, 0 to 1, and returns once the back is let go, or is cancelled with the gesture.
 * A back with no gesture has nothing to collect. The app passes its own in, on Android predictive back.
 */
val LocalPredictiveBack =
    staticCompositionLocalOf<@Composable (enabled: Boolean, onBack: suspend (progress: Flow<Float>) -> Unit) -> Unit> {
        error("No predictive back: the app provides it")
    }
