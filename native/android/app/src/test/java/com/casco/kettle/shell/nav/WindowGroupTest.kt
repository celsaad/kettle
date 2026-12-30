package com.casco.kettle.shell.nav

import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import org.junit.Assert.assertEquals
import org.junit.Test

/** The plan's size groups at their edges (#683): widths at 600 and 840dp, short under 480dp tall. */
class WindowGroupTest {
    /** Android's reading of the window, which the one from its size alone, the iPhone's, has to agree with. */
    private fun group(
        widthDp: Int,
        heightDp: Int,
    ): WindowGroup {
        val group = windowGroupOf(WindowSizeClass(minWidthDp = widthDp, minHeightDp = heightDp))
        assertEquals(group, windowGroupOf(widthDp.dp, heightDp.dp))
        return group
    }

    @Test
    fun `widths split at 600 and 840dp`() {
        assertEquals(WidthGroup.Compact, group(599, 900).width)
        assertEquals(WidthGroup.Medium, group(600, 900).width)
        assertEquals(WidthGroup.Medium, group(839, 900).width)
        assertEquals(WidthGroup.Wide, group(840, 900).width)
        assertEquals(WidthGroup.Wide, group(1600, 900).width)
    }

    /** The runner measures its own room, by the same two widths, with no `WindowSizeClass` to ask. */
    @Test
    fun `the widths the shared screens split at are Android's`() {
        assertEquals(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND, MEDIUM_WIDTH_DP)
        assertEquals(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND, WIDE_WIDTH_DP)
    }

    @Test
    fun `short is under 480dp tall, whatever the width`() {
        assertEquals(WindowGroup(WidthGroup.Compact, short = true), group(411, 479))
        assertEquals(WindowGroup(WidthGroup.Compact, short = false), group(411, 480))
        assertEquals(WindowGroup(WidthGroup.Wide, short = true), group(1067, 260))
    }

    @Test
    fun `the rail is for medium and wide, short or not`() {
        assertEquals(false, group(599, 900).rail)
        assertEquals(true, group(600, 900).rail)
        assertEquals(true, group(1067, 260).rail)
    }
}
