package com.casco.kettle.shell.nav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which layer draws each stacked screen (#569, #584): only what is above the framed sheet goes over it. */
class StackLayersTest {
    private val settings = StackEntry(1, Route(Destination.Settings))
    private val support = StackEntry(2, Route(Destination.Support))
    private val detail = StackEntry(3, Route(Destination.ExerciseDetail, mapOf("id" to "dips")))

    @Test
    fun `a sheet over a pushed screen is framed, the pushed screen under the frame`() {
        val layers = StackLayers(listOf(settings, support), playing = null)

        assertEquals(support, layers.framed)
        assertEquals(listOf(settings), layers.pushedUnderFrame)
        assertEquals(emptyList<StackEntry>(), layers.pushedOverFrame)
    }

    @Test
    fun `a pushed screen a link opened over a sheet goes over the frame, the sheet in it`() {
        val layers = StackLayers(listOf(support, settings), playing = null)

        assertEquals(support, layers.framed)
        assertEquals(listOf(settings), layers.pushedOverFrame)
        assertEquals(emptyList<StackEntry>(), layers.pushedUnderFrame)
    }

    @Test
    fun `a sheet between two pushed screens covers the lower one and puts the top over the frame`() {
        val layers = StackLayers(listOf(settings, support, detail), playing = null)

        assertEquals(support, layers.framed)
        assertEquals(listOf(detail), layers.pushedOverFrame)
        assertEquals(emptyList<StackEntry>(), layers.pushedUnderFrame)
        assertEquals(listOf(settings), layers.covered)
    }

    @Test
    fun `pushed screens alone have no frame`() {
        val layers = StackLayers(listOf(settings, detail), playing = null)

        assertNull(layers.framed)
        assertEquals(listOf(settings, detail), layers.pushedUnderFrame)
    }
}
