package com.casco.kettle.shell.nav

import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.window.core.layout.WindowSizeClass

/**
 * The window's size group (`docs/adaptive-layout-plan.md`): how wide it is, and whether it is short.
 * Layouts branch on this and never on the device, so a foldable, a tablet in either orientation,
 * split-screen and a desktop window each get the layout their window's size asks for.
 */
@Immutable
internal data class WindowGroup(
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

/** Under 600dp, 600–840dp, and 840dp and up: Android's compact, medium and expanded-or-wider widths. */
internal enum class WidthGroup { Compact, Medium, Wide }

/** [sizeClass] as a group, Android's breakpoints taken as they are. */
internal fun windowGroupOf(sizeClass: WindowSizeClass) =
    WindowGroup(
        width =
            when {
                sizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND) -> WidthGroup.Wide
                sizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND) -> WidthGroup.Medium
                else -> WidthGroup.Compact
            },
        short = !sizeClass.isHeightAtLeastBreakpoint(WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND),
    )

/** The window's group now, read once at the shell and handed down through [LocalWindowGroup]. */
@Composable
internal fun currentWindowGroup(): WindowGroup = windowGroupOf(currentWindowAdaptiveInfoV2().windowSizeClass)

/** The group [Shell] read for its window; a phone's outside one, as in a screen's own test. */
internal val LocalWindowGroup = compositionLocalOf { WindowGroup.Phone }
