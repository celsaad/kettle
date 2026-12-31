package com.casco.kettle.shell.nav

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The window's size group (`docs/adaptive-layout-plan.md`): how wide it is, and whether it is short.
 * Layouts branch on this and never on the device, so a foldable, a tablet in either orientation,
 * split-screen and a desktop window each get the layout their window's size asks for.
 */
@Immutable
data class WindowGroup(
    val width: WidthGroup,
    /** Under 480dp tall, with any width: a phone in split-screen, a short desktop window. */
    val short: Boolean,
) {
    /** The tabs go in a rail at the side from 600dp wide, whatever the height (#659). */
    val rail: Boolean get() = width != WidthGroup.Compact

    companion object {
        /** A phone held upright: what every screen was laid out for before the groups. */
        val Phone = WindowGroup(WidthGroup.Compact, short = false)
    }
}

/** Where [WidthGroup.Medium] starts, in dp: Android's own breakpoint, as `WindowSizeClass` has it. */
const val MEDIUM_WIDTH_DP = 600

/** Where [WidthGroup.Wide] starts, in dp, likewise. */
const val WIDE_WIDTH_DP = 840

/** Under this tall a window is [WindowGroup.short], in dp, likewise. */
private const val SHORT_HEIGHT_DP = 480

/** The group of a window [width] by [height], for a platform with no size classes of its own. */
fun windowGroupOf(
    width: Dp,
    height: Dp,
) = WindowGroup(
    width =
        when {
            width >= WIDE_WIDTH_DP.dp -> WidthGroup.Wide
            width >= MEDIUM_WIDTH_DP.dp -> WidthGroup.Medium
            else -> WidthGroup.Compact
        },
    short = height < SHORT_HEIGHT_DP.dp,
)

/** Under 600dp, 600–840dp, and 840dp and up: Android's compact, medium and expanded-or-wider widths. */
enum class WidthGroup { Compact, Medium, Wide }

/** The group of the window the shell is in, as the app reads it; a phone's outside one, as in a screen's own test. */
val LocalWindowGroup = compositionLocalOf { WindowGroup.Phone }

/** The widest a sheet gets, centred on a wider screen; the runner's own sheets take it too. */
val SheetMaxWidth = 640.dp

/**
 * Clear of what stands at the window's sides: a phone's camera on its side, or a closed iPhone Duo's, over its clock
 * and battery in the top corner (#797). Painted under by whoever asks, so the background still reaches the edge.
 * Nothing on a phone held upright.
 */
@Composable
internal fun Modifier.clearOfSides(sides: WindowInsetsSides = WindowInsetsSides.Horizontal): Modifier =
    windowInsetsPadding(WindowInsets.safeDrawing.only(sides))

/** What [clearOfSides] takes off the window's width, in pixels, both sides together. */
@Composable
internal fun widthOfSides(): Int {
    val safe = WindowInsets.safeDrawing
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    // Derived, since the keyboard is in there too, and would compose the caller again on each frame of its slide.
    val width by remember(safe, density, direction) {
        derivedStateOf { safe.getLeft(density, direction) + safe.getRight(density, direction) }
    }
    return width
}
