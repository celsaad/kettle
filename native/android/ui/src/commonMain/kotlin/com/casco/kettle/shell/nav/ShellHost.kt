package com.casco.kettle.shell.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.casco.kettle.shell.files.LocalLatestFiles
import com.casco.kettle.shell.runner.RecoveryPrompt
import com.casco.kettle.shell.theme.KettleTheme
import kotlinx.coroutines.flow.count
import kotlin.coroutines.cancellation.CancellationException

/**
 * The app's chrome in one composition (#377): the tab with its bar, the pushed screens, the sheet over a
 * scrim and the runner, siblings stacked in that order and all following the [navigator]. From 600dp wide
 * the bar is a rail at the side, beside the tab and the pushed screens ([WindowGroup]). [content] is
 * the screen each route draws: the route table, or a test's stand-ins.
 *
 * Everything under the top layer stays drawn, live, and is [Inert]: it takes no touch and TalkBack
 * doesn't reach it. The sheet's transitions ([ShellMotion]) move these layers in place, so the screen a
 * sheet covers is the live one under its scrim, not a picture of it. A stacked screen none of them
 * shows stays composed too, undrawn ([Covered]), so back to it finds it as it was left (#569).
 *
 * Every dismissal (the ×, hardware and predictive back, a grabber drag) is a back, which asks before it
 * drops an edit ([UnsavedConfirm]). Two of Material's are left out on purpose: a scrim tap and a drag from
 * the content are easily made by accident, and over an editor each would put that question up unmeant.
 */
@Composable
fun Shell(
    navigator: Navigator,
    content: @Composable (Route) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val motion = remember(navigator) { ShellMotion(navigator, scope) }
    DisposableEffect(navigator, motion) {
        navigator.moves = motion
        onDispose { if (navigator.moves === motion) navigator.moves = null }
    }
    var size by remember { mutableStateOf(IntSize.Zero) }
    // Where a pushed screen comes from and leaves by: the end, which is the left in a right-to-left layout,
    // as Back's chevron mirrors. The sides count, though nothing is laid out there: short of them it would
    // stop, or start, with its edge still showing.
    val direction = LocalLayoutDirection.current
    val density = LocalDensity.current
    val sides = WindowInsets.safeDrawing.let { it.getLeft(density, direction) + it.getRight(density, direction) }
    val endward = (size.width + sides) * if (direction == LayoutDirection.Rtl) -1f else 1f
    SideEffect { motion.endward = endward }
    val requestBack = backRequest(navigator, motion)
    SheetBack(navigator, motion)
    val latestContent = rememberUpdatedState(content)
    val screens = remember { StackedScreens(latestContent) }

    val playing = motion.playing
    val runner = navigator.runnerShown
    val group = LocalWindowGroup.current
    val layers = stackLayersOf(navigator, playing, group, screens)
    val shown = layers.shown
    val pushedLayer: @Composable (StackEntry) -> Unit = { entry ->
        PushedLayer(entry, shown, playing, interactiveTop = shown.sheet == null && !runner, motion, endward, screens)
    }
    var railWidth by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize()) {
        // From 600dp the tabs are a rail, and the tab and pushed screens sit beside it (#659); sheets and
        // the runner still cover it, so they are laid out over the whole window, below. Painted to the window's
        // edges: under the sides and an iPad's home indicator there is only the window, which is white.
        Row(Modifier.fillMaxSize().background(KettleTheme.colors.background).clearOfSides()) {
            if (group.rail) ShellRail(navigator, Modifier.onSizeChanged { railWidth = it.width })
            Box(Modifier.weight(1f).fillMaxHeight().onSizeChanged { size = it }) {
                Covered(layers.covered, screens)
                SplashExit(LocalLatestFiles.current, LocalSplashExit.current)
                TabAndPane(navigator, layers, screens, content)
                for (entry in layers.pushedUnderFrame) pushedLayer(entry)
            }
        }
        if (layers.framed != null || playing?.leavingSheet != null) {
            Scrim(motion)
            SheetFrame(
                layers.framed,
                playing?.leavingSheet,
                interactive = shown.sheet != null && !runner,
                motion,
                frameHeight = size.height.toFloat(),
                requestBack,
                screens,
            )
        }
        // A pushed screen over a sheet sits beside the rail too, which stays under the sheet's scrim.
        if (layers.pushedOverFrame.isNotEmpty()) {
            BesideRail(
                if (group.rail) railWidth else 0,
            ) { for (entry in layers.pushedOverFrame) pushedLayer(entry) }
        }
        // The runner (#302), full screen over everything, the sheet it grew from included.
        NativeRunner(navigator, content)
        // The launch's Resume / Finish prompt (#307): a dialog, a window of its own over every layer.
        RecoveryPrompt()
        // A back, a link or a share that would remove unsaved changes, asking first (#569, #766).
        UnsavedConfirm(navigator)
    }
}

/**
 * The tab's screen with the bar under it, if [bar]; both out of reach while a sheet or the runner covers
 * them. What [pane] takes sits beside the tab rather than over it, so it leaves the tab in reach.
 */
@Composable
internal fun TabLayer(
    navigator: Navigator,
    bar: Boolean,
    pane: List<StackEntry>,
    content: @Composable (Route) -> Unit,
) {
    // The bar stays under what covers the tab, as it was under the sheet's scrim when that was a picture.
    // Any stacked screen covers the tab, a pushed one included; the rail's rule differs there ([ShellRail]).
    val covered = navigator.entries.any { it !in pane } || navigator.runnerShown
    Inert(covered) {
        CompositionLocalProvider(LocalReachable provides !covered) {
            // The tab screens pad only the status bar: the bar under them took the navigation bar's inset,
            // so beside the rail the column takes it, or a tablet's taskbar would sit over their foot.
            val foot =
                if (bar) {
                    Modifier
                } else {
                    Modifier.windowInsetsPadding(
                        WindowInsets.navigationBars.only(WindowInsetsSides.Bottom),
                    )
                }
            Column(Modifier.fillMaxSize().then(foot)) {
                Box(Modifier.weight(1f)) { Destinations(navigator, content) }
                if (bar) TabBar(navigator.tab, navigator::select)
            }
        }
    }
}

/**
 * Back while a sheet or a pushed screen shows, with Material's predictive motion first: a sheet shrinks
 * towards its bottom, a pushed screen starts out by its side. Composed before any screen, so a screen's
 * own back handler, the runner's, still comes first; the activity's, for the tabs, comes after.
 *
 * How far a pushed screen follows, and whether a sheet does at all, is the platform's ([EdgeSwipe]).
 */
@Composable
private fun SheetBack(
    navigator: Navigator,
    motion: ShellMotion,
) {
    val swipe = LocalEdgeSwipe.current
    LocalPredictiveBack.current(navigator.place.stacked) { progress ->
        // A swipe has progress to follow and a control's back has none, so the × still closes the sheet.
        val follows = swipe.closesSheets || navigator.place == Place.Pushed
        if (!follows && progress.count() > 0) return@current
        // A transition cut short leaves the sheet where it had got to, and the gesture goes on from there.
        motion.grab(back = true)
        // What the hand took: a share or a link arriving mid-gesture opens over it, and the release is no
        // back off what arrived, which would flash in and leave. A burial under it still commits.
        val held = navigator.entries.lastOrNull()
        val pushed = navigator.place == Place.Pushed
        val startX = motion.backX.floatValue
        val startScale = motion.backScale.floatValue
        try {
            // Collected once, above or here: the platform's flow may refuse a second time.
            if (follows) progress.collect { motion.followBack(it, pushed, startX, startScale, swipe.slide) }
        } catch (cancelled: CancellationException) {
            motion.settleBack()
            throw cancelled
        }
        // Enabled only while a sheet or a pushed screen shows, but the runner can open in the same turn, and
        // the navigator then drops the back; or it holds it, over unsaved changes, for an answer. Either way the
        // shrink, or the drag, has to come undone rather than stay part way.
        val before = navigator.entries
        // Not `motion.following`: a burial under the top clears that, and its release still commits. A gesture
        // begun on nothing (the stack emptied before it started) commits to nothing.
        if (held != null && before.lastOrNull() == held) navigator.back()
        if (navigator.entries === before) motion.settleBack()
    }
}

/**
 * [entry] as a pushed screen: leaving, showing, or under the one showing, and reachable when it shows
 * and [interactiveTop] says nothing covers the top. Keyed by the opening's id, not the route: a route
 * opened again while it's still leaving is a new screen.
 */
@Suppress("LongParameterList") // Each is what the layer draws from; a holder would serve one call site.
@Composable
private fun PushedLayer(
    entry: StackEntry,
    shown: Shown,
    playing: Motion?,
    interactiveTop: Boolean,
    motion: ShellMotion,
    endward: Float,
    screens: StackedScreens,
) = key(entry.id) {
    val stacking =
        when (entry) {
            playing?.leavingPushed -> Stacking.Leaving
            shown.pushed -> Stacking.Shown
            else -> Stacking.Beneath
        }
    val interactive = stacking == Stacking.Shown && interactiveTop
    PushedScreen(stacking, interactive, motion, endward) { screens.of(entry)(Reach(interactive)) }
}

/** Where a pushed screen is in its stack: the one showing, the one under it, or one leaving. */
private enum class Stacking { Beneath, Shown, Leaving }

/**
 * A pushed screen (#489): full frame from the top, under the status bar with its Back row first, with no
 * chrome and no scrim, opaque in the theme's background.
 *
 * It stays composed under a sheet, under the screen pushed over it and under the runner, so it isn't
 * composed afresh when it shows again ([StackedScreens]).
 */
@Composable
private fun PushedScreen(
    stacking: Stacking,
    interactive: Boolean,
    motion: ShellMotion,
    endward: Float,
    content: @Composable () -> Unit,
) {
    val playing = motion.playing
    Inert(
        !interactive,
        Modifier.fillMaxSize().graphicsLayer {
            if (stacking != Stacking.Beneath) {
                val leaving = stacking == Stacking.Leaving
                draw(pushedLook(playing, motion.progress.floatValue, leaving, endward, motion.backX.floatValue))
            }
        },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(KettleTheme.colors.background)
                .clearOfSides()
                .statusBarsPadding(),
        ) { content() }
    }
}

/** Material's scrim, black at 32%, over what the sheet covers. It takes every touch and does nothing with it. */
@Composable
private fun Scrim(motion: ShellMotion) {
    val playing = motion.playing
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = scrimAlpha(playing, motion.progress.floatValue) }
            .background(SCRIM)
            .pointerInput(Unit) {},
    )
}

/**
 * The sheet (#155, #179): its top at the status bar plus [TOP_GAP], capped at [SheetMaxWidth] and centred,
 * the top corners rounded, with the grabber and × over its strip. A sheet over a sheet replaces it inside
 * the one frame, the [leaving] screen live until it has gone. In a phone's width it runs to both edges and what is
 * on it keeps clear of the sides; wider, it is centred between them. Growing into the runner and back, it's laid
 * out full frame, square, with no chrome.
 */
@Suppress("LongParameterList") // Each is what one part of the frame draws from; a holder would serve one call site.
@Composable
private fun SheetFrame(
    shown: StackEntry?,
    leaving: StackEntry?,
    interactive: Boolean,
    motion: ShellMotion,
    frameHeight: Float,
    requestBack: () -> Unit,
    screens: StackedScreens,
) {
    val playing = motion.playing
    val full = playing?.transition.growing()
    val density = LocalDensity.current
    val gap = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + TOP_GAP
    val frame = Frame(offscreen = frameHeight, top = with(density) { gap.toPx() })
    SideEffect { motion.frame = frame }
    val radius = with(density) { RADIUS.toPx() }
    val flingAt = with(density) { ShellMotion.FLING_DP_PER_S.dp.toPx() }
    val place =
        if (full) {
            Modifier.fillMaxSize()
        } else {
            Modifier
                .padding(
                    top = gap,
                ).widthIn(max = SheetMaxWidth)
                .fillMaxSize()
        }
    val flick = remember { FlickSpeed() }
    val between = if (LocalWindowGroup.current.rail && !full) Modifier.clearOfSides() else Modifier
    Box(Modifier.fillMaxSize().readsFlick(flick).then(between), contentAlignment = Alignment.TopCenter) {
        Box(
            place
                .graphicsLayer {
                    val p = motion.progress.floatValue
                    draw(frameLook(playing, p, frame, motion.dragY.floatValue, motion.backScale.floatValue))
                    val corner = radius * cornerFraction(playing, p)
                    shape = RoundedCornerShape(topStart = corner, topEnd = corner, bottomEnd = 0f, bottomStart = 0f)
                    clip = true
                }.background(KettleTheme.colors.background)
                // The × and the grabber read first in here, then the screen (SheetChrome's traversal indices).
                .semantics { isTraversalGroup = true },
        ) {
            for (entry in listOfNotNull(shown, leaving)) {
                key(entry.id) {
                    SheetScreen(entry == leaving, interactive, motion) {
                        screens.of(entry)(Reach(entry != leaving && interactive))
                    }
                }
            }
            if (!full) {
                val drag =
                    GrabberDrag(
                        onDrag = motion::drag,
                        onStarted = motion::grab,
                        onStopped = { velocity -> motion.letGo(velocity, frameHeight, flingAt, requestBack) },
                        flick = flick,
                        immediately = motion.settling,
                    )
                Inert(!interactive, Modifier.clearOfSides()) { SheetChrome(requestBack, drag) }
            }
        }
    }
}

/**
 * One sheet's screen inside the sheet, arriving or [leaving], its own traversal group so its order is
 * its own. It starts below the strip the chrome draws over, as RN's `ModalHeader` left it.
 */
@Composable
private fun SheetScreen(
    leaving: Boolean,
    interactive: Boolean,
    motion: ShellMotion,
    content: @Composable () -> Unit,
) {
    val playing = motion.playing
    val shift = with(LocalDensity.current) { ShellMotion.SHARED_AXIS_DP.dp.toPx() }
    Inert(
        leaving || !interactive,
        Modifier
            .fillMaxSize()
            .graphicsLayer { draw(sheetContentLook(playing, motion.progress.floatValue, leaving, shift)) }
            .semantics { isTraversalGroup = true },
    ) {
        val colors = KettleTheme.colors
        Box(
            Modifier
                .fillMaxSize()
                .background(colors.background)
                .clearOfSides()
                .padding(top = SheetStripHeight),
        ) {
            content()
        }
    }
}

/**
 * [content], or while [inert], [content] drawn as it is but out of reach: no touch lands in it, TalkBack
 * neither reads it nor moves into it, and focus leaves it and can't move back in. What a layer above
 * covers, or a screen on its way out.
 *
 * The focus it held is cleared as it turns inert, in the same frame, before the layer now on top can
 * focus anything of its own; with it goes the keyboard a covered field had up. That clear runs as an
 * effect of the frame the layer turns inert in, so a screen arriving on top that requests focus from a
 * SideEffect or a DisposableEffect composed before this layer would have it cleared: screens request
 * focus from a LaunchedEffect, which runs after.
 */
@Composable
internal fun Inert(
    inert: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    // Not state: read as the layer turns inert, never drawn.
    val focused = remember { booleanArrayOf(false) }
    DisposableEffect(inert) {
        if (inert && focused[0]) focusManager.clearFocus(force = true)
        onDispose {}
    }
    Box(
        modifier
            .then(if (inert) Modifier.clearAndSetSemantics {} else Modifier)
            .focusProperties { onEnter = { if (inert) cancelFocusChange() } }
            .onFocusChanged { focused[0] = it.hasFocus }
            .focusGroup(),
    ) {
        content()
        if (inert) {
            Box(
                Modifier.matchParentSize().pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                    }
                },
            )
        }
    }
}

/** Sets a layer to [look]. */
private fun GraphicsLayerScope.draw(look: Look) {
    translationX = look.translationX
    translationY = look.translationY
    scaleX = look.scale
    scaleY = look.scale
    alpha = look.alpha
    transformOrigin = look.origin
}

private val TOP_GAP = 12.dp

private val RADIUS = 16.dp

/** Material's scrim: black at 32%. Decorative, with nothing set on it, so no contrast pairing. */
private val SCRIM = Color(red = 0, green = 0, blue = 0, alpha = 82)
