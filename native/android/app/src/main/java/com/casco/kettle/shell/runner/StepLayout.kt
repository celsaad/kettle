package com.casco.kettle.shell.runner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import com.casco.kettle.shell.theme.MaxContentWidth
import com.casco.kettle.shell.theme.Spacing

/**
 * Top, middle and the controls down the screen, [bottom] last: the middle centred in the room left, and
 * everything above the pinned rows scrolling together once it can't fit, with a fade at the foot while
 * there is more below. At 200% text on a short phone a paused EMOM's line, clock, hint and stepper pushed
 * Back and Done off the bottom (#477), and at 320×480dp the reps screen's top alone outgrew the room and
 * squeezed Back to nothing (#521).
 *
 * On a phone with [SHORT_STEP] of room or more, [controls] are pinned with [bottom]. With less, a phone in
 * split-screen or a short desktop window (#654), only [bottom] is pinned and [controls] scroll at the
 * foot of the rest: pinned, the effort track left the top and middle a strip too thin to show the reps
 * step's load and reps, and nothing said they were there. The cut-off is the step's own room, not the
 * window's height class: a 480dp window, not short by Android's classes, had the same strip.
 *
 * In a window 600dp wide or more ([LocalRunnerFit]) with room past the cut-off, the middle is fitted to
 * the room instead ([FittedStep]), and a [split] step from 840dp puts it right of everything else
 * ([SplitStep]); only the reps step splits. The controls stay at 1x in both (#684), and so does [under]:
 * the controls that read with the number (a rest's −15s and +30s, a reps stepper, a load), which a phone
 * draws in the middle's column right under it and a wider window under the fitted region.
 *
 * In the fitted layout [under], [leads] and [controls] scroll with the rest, at its foot, and only [bottom] is
 * pinned.
 *
 * [leads] is what the step logs that the number doesn't show, an EMOM's reps this minute (#730). It reads
 * after [under] everywhere but a short room, where it comes before the middle, so at 200% text on a small
 * phone it isn't a scroll below the clock. What only adjusts the clock, a rest's −15s and +30s, stays in
 * [under]: the clock is what those steps are for. A step whose top alone fills a short room's scroll puts
 * its logged control in [top] instead, after the name (the reps and loaded-distance steps' load, #721).
 *
 * The slots are movable, so a step whose room crosses the cut-off or a width class (a window dragged, the
 * keyboard up, a foldable opened) keeps what top, middle, under, leads and bottom remember: a load row a tap
 * revealed, an interval's load kept on screen at 0. [controls] don't, crossing short or 600dp: they move in or
 * out of a scroll's own subcomposition, which doesn't carry state across. Nothing there remembers anything
 * today (the effort track, a logged panel); keep it that way, or hoist it. The same holds for a load that a
 * short room moves from [under] into [top] (#721, #730): it is a new LoadControl on the far side of the cut-off,
 * which is safe only because LoadControl remembers nothing; its weight is the session's.
 *
 * The top block is RN's 4dp rhythm, the name and last time's row taking a step more. The controls sit 8dp
 * apart, as RN's Done under Pause.
 */
@Suppress("LongParameterList") // Six slots each placed apart, and the split: a holder only renames them.
@Composable
internal fun StepLayout(
    top: @Composable ColumnScope.() -> Unit,
    middle: @Composable ColumnScope.() -> Unit,
    bottom: @Composable () -> Unit,
    controls: @Composable ColumnScope.() -> Unit = {},
    under: @Composable ColumnScope.() -> Unit = {},
    leads: @Composable ColumnScope.() -> Unit = {},
    split: Boolean = false,
) {
    val topNow by rememberUpdatedState(top)
    val controlsNow by rememberUpdatedState(controls)
    val bottomNow by rememberUpdatedState(bottom)
    val topSlot =
        remember { movableContentOf { Column(verticalArrangement = Arrangement.spacedBy(Spacing.one)) { topNow() } } }
    val middleSlot = rememberCentredSlot(middle, Arrangement.spacedBy(Spacing.two, Alignment.CenterVertically))
    val underSlot = rememberCentredSlot(under)
    val leadsSlot = rememberCentredSlot(leads)
    val controlsSlot =
        remember {
            movableContentOf {
                Column(
                    verticalArrangement = Arrangement.spacedBy(Spacing.two),
                ) { controlsNow() }
            }
        }
    val bottomSlot = remember { movableContentOf { bottomNow() } }
    // Past the short cut-off [leads] reads where it always has, under the number after [under].
    val underAndLeads = @Composable { Stacked(Modifier.fillMaxWidth(), listOf(underSlot, leadsSlot)) }
    val fit = LocalRunnerFit.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val short = maxHeight < SHORT_STEP
        // Read by a step that orders its top for a short room (#721); provided where the slots are placed,
        // so the movable content sees it.
        CompositionLocalProvider(LocalShortStep provides short) {
            when {
                // A short window keeps #654's rule at any width: the room is the height's, and there's none to fit.
                fit == RunnerFit.Compact || short -> {
                    // One column, so a phone's middle reads as it always has: the number, then what sets it.
                    // In a short room what gets logged leads it (#730), as the reps step's load does (#721).
                    val order =
                        if (short) {
                            listOf(
                                leadsSlot,
                                middleSlot,
                                underSlot,
                            )
                        } else {
                            listOf(middleSlot, underSlot, leadsSlot)
                        }
                    val middleAndUnder = @Composable { Stacked(Modifier.fillMaxWidth(), order) }
                    PhoneStep(topSlot, middleAndUnder, controlsSlot, bottomSlot, short)
                }

                split && fit == RunnerFit.Wide -> {
                    SplitStep(topSlot, middleSlot, underAndLeads, controlsSlot, bottomSlot)
                }

                else -> {
                    FittedStep(topSlot, middleSlot, underAndLeads, controlsSlot, bottomSlot)
                }
            }
        }
    }
}

/** [content] in a centred column the width of the slot, movable so it keeps its state across the layouts. */
@Composable
private fun rememberCentredSlot(
    content: @Composable ColumnScope.() -> Unit,
    arrangement: Arrangement.Vertical = Arrangement.spacedBy(Spacing.two),
): @Composable () -> Unit {
    val latest by rememberUpdatedState(content)
    return remember {
        movableContentOf {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = arrangement,
            ) { latest() }
        }
    }
}

/**
 * A phone's step: the top and middle scrolling as one above the pinned rows, [controls] joining the scroll
 * when [short]. In a phone's column, centred, in the wide one a short wide window gives it.
 */
@Composable
private fun PhoneStep(
    top: @Composable () -> Unit,
    middle: @Composable () -> Unit,
    controls: @Composable () -> Unit,
    bottom: @Composable () -> Unit,
    short: Boolean,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = MaxContentWidth).fillMaxSize()) {
            ScrollingSlots(Modifier.weight(1f).fillMaxWidth(), top, middle, controls.takeIf { short })
            Column(Modifier.padding(top = if (short) Spacing.two else 0.dp), Arrangement.spacedBy(Spacing.two)) {
                if (!short) controls()
                bottom()
            }
        }
    }
}

/**
 * A window 600dp wide or more, stacked (#684): the top, the middle fitted to the room left ([FitToSpace]), and
 * what's under it, the controls and the bottom row at 1x, centred. The top and everything at 1x are at most
 * [CONTROLS_MAX_WIDTH] wide, so a load's − and + don't sit a tablet apart. Every step but a wide window's reps,
 * so a timed step is one centred clock. Above the bottom row it scrolls, with the phone's fade, once even a 1x
 * middle can't fit: a window just past [SHORT_STEP] at 200% text otherwise drew the counter over the effort
 * track, the overlap #477 fixed on phones.
 */
@Composable
private fun FittedStep(
    top: @Composable () -> Unit,
    middle: @Composable () -> Unit,
    under: @Composable () -> Unit,
    controls: @Composable () -> Unit,
    bottom: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        ScrollingSlots(
            Modifier.weight(1f).fillMaxWidth(),
            top = { AtControlsWidth(top) },
            middle = { FitToSpace(Modifier.fillMaxWidth().padding(vertical = Spacing.three)) { middle() } },
            foot = { AtControlsWidth { Stacked(Modifier.fillMaxWidth(), listOf(under, controls)) } },
        )
        Box(Modifier.padding(top = Spacing.two).widthIn(max = CONTROLS_MAX_WIDTH).fillMaxWidth()) { bottom() }
    }
}

/**
 * The reps step from 840dp (#684): the exercise, its load, the effort and Log set down a left column, the
 * counter fitted to the right. Narrower, the two columns left the counter too little room to grow.
 */
@Composable
private fun SplitStep(
    top: @Composable () -> Unit,
    middle: @Composable () -> Unit,
    under: @Composable () -> Unit,
    controls: @Composable () -> Unit,
    bottom: @Composable () -> Unit,
) {
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(Spacing.four)) {
        // Not filling its share, or the share's exact width would override the cap.
        Column(
            Modifier
                .weight(1f, fill = false)
                .widthIn(max = CONTROLS_MAX_WIDTH)
                .fillMaxWidth()
                .fillMaxHeight(),
        ) {
            Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) { top() }
            Column(Modifier.padding(top = Spacing.two), verticalArrangement = Arrangement.spacedBy(Spacing.two)) {
                controls()
                bottom()
            }
        }
        ScrollingSlots(
            Modifier.weight(SPLIT_COUNTER_WEIGHT).fillMaxHeight(),
            // ScrollingSlots measures one node per slot, so an empty top is still a box.
            top = { Box(Modifier) },
            middle = { FitToSpace(Modifier.fillMaxWidth().padding(vertical = Spacing.three)) { middle() } },
            foot = { AtControlsWidth(under) },
        )
    }
}

/** [content] centred, at most [CONTROLS_MAX_WIDTH] wide. */
@Composable
private fun AtControlsWidth(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = CONTROLS_MAX_WIDTH).fillMaxWidth()) { content() }
    }
}

/**
 * [contents] down a column, [Spacing.two] apart and centred both ways in the room they're given, with no gap
 * for one that draws nothing: a step with nothing under its number would otherwise sit 4dp off centre.
 */
@Composable
private fun Stacked(
    modifier: Modifier,
    contents: List<@Composable () -> Unit>,
) {
    Layout(contents, modifier) { slots, constraints ->
        val free = constraints.copy(minWidth = 0, minHeight = 0)
        val placed = slots.flatten().map { it.measure(free) }.filter { it.height > 0 }
        val gap = Spacing.two.roundToPx()
        val tall = placed.sumOf { it.height } + gap * (placed.size - 1).coerceAtLeast(0)
        val width = maxOf(constraints.minWidth, placed.maxOfOrNull { it.width } ?: 0)
        val height = maxOf(constraints.minHeight, tall)
        layout(width, height) {
            var y = (height - tall) / 2
            placed.forEach {
                it.place((width - it.width) / 2, y)
                y += it.height + gap
            }
        }
    }
}

/**
 * [content] measured as it is on a phone, [PHONE_WIDTH] at most, then scaled up to fill the room it was
 * given (never below 1x, at most [FIT_CAP]) and centred (#684). Scaled at layout time, in its layer, so
 * TalkBack reads it once and touches follow the scale. Measured at a phone's width rather than unbounded:
 * a row sharing its width among weighted children collapses without a bound, as the EMOM's "Reps this
 * minute" did, one letter to a line.
 */
@Composable
internal fun FitToSpace(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(content, modifier) { measurables, constraints ->
        val natural = minOf(constraints.maxWidth, PHONE_WIDTH.roundToPx())
        val placeable = measurables.single().measure(Constraints(maxWidth = natural))
        val width = constraints.maxWidth
        // In a scroll the height is unbounded and the room is the least it's given; a number taller than that
        // at 1x takes its own height, and the scroll takes the rest.
        val room = if (constraints.hasBoundedHeight) constraints.maxHeight else constraints.minHeight
        val scale =
            if (placeable.width == 0 || placeable.height == 0) {
                1f
            } else {
                minOf(width.toFloat() / placeable.width, room.toFloat() / placeable.height, FIT_CAP).coerceAtLeast(1f)
            }
        val height = maxOf(room, placeable.height)
        layout(width, height) {
            placeable.placeWithLayer((width - placeable.width) / 2, (height - placeable.height) / 2) {
                scaleX = scale
                scaleY = scale
            }
        }
    }
}

/**
 * [top], then [middle] centred in what's left, then [foot] if given at the bottom: as tall as the room
 * when they fit, and scrolling as one when they don't.
 */
@Composable
private fun ScrollingSlots(
    modifier: Modifier,
    top: @Composable () -> Unit,
    middle: @Composable () -> Unit,
    foot: (@Composable () -> Unit)?,
) {
    val scroll = rememberScrollState()
    val fade = runnerColors.background
    BoxWithConstraints(modifier) {
        Layout(
            contents = listOfNotNull(top, middle, foot),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .drawWithContent {
                        drawContent()
                        if (scroll.canScrollForward) {
                            val edge = FADE.toPx()
                            drawRect(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, fade),
                                    size.height - edge,
                                    size.height,
                                ),
                                topLeft = Offset(0f, size.height - edge),
                            )
                        }
                    }.verticalScroll(scroll)
                    .heightIn(min = maxHeight),
        ) { slots, constraints ->
            // The scroll leaves the height unbounded; the room is the minimum heightIn gives it.
            val free = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
            val head = slots[0].single().measure(free.copy(minWidth = 0))
            val tail = slots.getOrNull(2)?.single()?.measure(free)
            val tailRoom = tail?.height?.takeIf { it > 0 }?.let { it + Spacing.two.roundToPx() } ?: 0
            val rest = (constraints.minHeight - head.height - tailRoom).coerceAtLeast(0)
            val body = slots[1].single().measure(free.copy(minHeight = rest))
            val height = maxOf(constraints.minHeight, head.height + body.height + tailRoom)
            layout(constraints.maxWidth, height) {
                head.placeRelative(0, 0)
                body.placeRelative(0, head.height)
                tail?.placeRelative(0, height - tail.height)
            }
        }
    }
}

/**
 * Android's compact height cut-off, measured on the step's own room: below it the pinned controls leave the
 * top and middle too little.
 */
private val SHORT_STEP = 480.dp
private val FADE = 24.dp

/** Controls stay at 1x however wide the window (#684), and no wider than this: a 1000dp Log set reads as a banner. */
private val CONTROLS_MAX_WIDTH = 520.dp

/** The width a step's middle is measured at before it's fitted: a phone's, so it keeps a phone's proportions. */
private val PHONE_WIDTH = 360.dp

/** How far a fitted middle grows: past it, a 13-inch landscape tablet's clock is wider than it is useful. */
private const val FIT_CAP = 3.2f

/** The counter's share of a split step's width against the left column's 1. */
private const val SPLIT_COUNTER_WEIGHT = 1.3f

/** How wide the runner's window is (#684), which the step layouts branch on; a phone's outside the runner. */
internal enum class RunnerFit { Compact, Medium, Wide }

/** Under 600dp, 600–840dp, and 840dp and up: Android's width classes, measured on the runner's own room. */
internal fun runnerFitOf(width: Dp) =
    when {
        width.value >= WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND -> RunnerFit.Wide
        width.value >= WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND -> RunnerFit.Medium
        else -> RunnerFit.Compact
    }

internal val LocalRunnerFit = staticCompositionLocalOf { RunnerFit.Compact }

/** Whether the step has under [SHORT_STEP] of room, where only the bottom row is pinned (#654). */
internal val LocalShortStep = compositionLocalOf { false }
