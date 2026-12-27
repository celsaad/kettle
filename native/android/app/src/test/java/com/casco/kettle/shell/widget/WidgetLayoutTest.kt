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
    fun `two cells by one has no Start, however tall the row`() {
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

    @Test
    fun `large text drops lines and keeps Start`() {
        val large = at(320.dp, 180.dp, fontScale = 2f)

        assertEquals(StartPlace.Below, large.start)
        assertTrue(large.showDetail)
        assertFalse(large.showEquipment)
        assertEquals(1, large.nameLines)
    }
}
