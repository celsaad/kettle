package com.casco.kettle.shell.widget

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetLayoutTest {
    private fun at(
        width: Dp,
        height: Dp,
        fontScale: Float = 1f,
    ) = WidgetLayout.of(DpSize(width, height), fontScale)

    @Test
    fun `a narrow row has no Start, however tall`() {
        assertEquals(StartPlace.None, at(110.dp, 40.dp).start)
        assertEquals(StartPlace.None, at(170.dp, 100.dp).start)
    }

    @Test
    fun `one wide row puts Start beside the words`() {
        assertEquals(StartPlace.Beside, at(250.dp, 60.dp).start)
    }

    @Test
    fun `a row too short for a whole target has no Start`() {
        assertEquals(StartPlace.None, at(250.dp, 40.dp).start)
    }

    @Test
    fun `two rows put Start under them, and four cells add the equipment`() {
        val small = at(150.dp, 180.dp)
        assertEquals(StartPlace.Below, small.start)
        assertTrue(small.showDetail)
        assertFalse(small.showEquipment)

        assertTrue(at(320.dp, 180.dp).showEquipment)
    }

    // What the widget draws top to bottom, against the height it has: a line that doesn't fit whole is left out.
    @Test
    fun `no height cuts a line through`() {
        for (scale in listOf(1f, 1.3f, 2f)) {
            for (height in 40..240) {
                val layout = at(320.dp, height.dp, scale)
                val details = listOf(layout.showDetail, layout.showEquipment).count { it }
                if (layout.start != StartPlace.Below) continue
                val drawn = 12 + 27 * scale * layout.nameLines + 18 * scale * details + 12 + 48 + 12
                assertTrue("$height at $scale draws $drawn", drawn <= height)
            }
        }
    }

    @Test
    fun `large text needs a wider row for Start beside it`() {
        assertEquals(StartPlace.Beside, at(200.dp, 70.dp).start)
        assertEquals(StartPlace.None, at(200.dp, 70.dp, fontScale = 2f).start)
    }

    @Test
    fun `a message takes the lines it has room for, and always one`() {
        assertEquals(1, at(110.dp, 40.dp).messageLines)
        assertEquals(2, at(130.dp, 60.dp, fontScale = 1.3f).messageLines)
        assertEquals(1, at(110.dp, 40.dp, fontScale = 2f).messageLines)
    }

    @Test
    fun `large text drops lines and keeps Start`() {
        val large = at(320.dp, 180.dp, fontScale = 2f)

        assertEquals(StartPlace.Below, large.start)
        assertTrue(large.showDetail)
        assertFalse(large.showEquipment)
        assertEquals(1, large.nameLines)
    }
}
