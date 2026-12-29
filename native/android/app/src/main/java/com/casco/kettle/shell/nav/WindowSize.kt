package com.casco.kettle.shell.nav

import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.window.core.layout.WindowSizeClass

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
