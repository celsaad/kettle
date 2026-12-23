package com.casco.kettle.shell.nav

import androidx.window.core.layout.WindowSizeClass
import org.junit.Assert.assertEquals
import org.junit.Test

/** The plan's size groups at their edges (#683): widths at 600 and 840dp, short under 480dp tall. */
class WindowGroupTest {
    private fun group(
        widthDp: Int,
        heightDp: Int,
    ) = windowGroupOf(WindowSizeClass(minWidthDp = widthDp, minHeightDp = heightDp))

    @Test
    fun `widths split at 600 and 840dp`() {
        assertEquals(WidthGroup.Compact, group(599, 900).width)
        assertEquals(WidthGroup.Medium, group(600, 900).width)
        assertEquals(WidthGroup.Medium, group(839, 900).width)
        assertEquals(WidthGroup.Wide, group(840, 900).width)
        assertEquals(WidthGroup.Wide, group(1600, 900).width)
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
