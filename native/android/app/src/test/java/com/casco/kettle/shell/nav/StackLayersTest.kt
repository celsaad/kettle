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

    private val program = StackEntry(4, Route(Destination.ProgramDetail, mapOf("programId" to "strength")))

    @Test
    fun `the pane draws the top of its run, which is no pushed screen, and covers the run under it`() {
        val layers = StackLayers(listOf(detail, program), playing = null, pane = listOf(detail, program))

        assertEquals(program, layers.paneTop)
        assertEquals(emptyList<StackEntry>(), layers.pushedUnderFrame)
        assertEquals(listOf(detail), layers.covered)
    }

    @Test
    fun `a pushed screen over the pane's run covers it, the run's top under it in the pane`() {
        val layers = StackLayers(listOf(detail, settings), playing = null, pane = listOf(detail))

        assertEquals(detail, layers.paneTop)
        assertEquals(listOf(settings), layers.pushedUnderFrame)
    }

    @Test
    fun `a detail leaving the pane empties it, rather than sliding off as a pushed screen`() {
        val memory = PaneMemory().apply { update(listOf(detail), pane = listOf(detail), leaving = null) }
        val back = Motion(Transition.None, leavingPushed = detail)

        val layers = StackLayers(emptyList(), back, pane = emptyList(), left = memory)
        memory.update(emptyList(), pane = emptyList(), leaving = detail)
        val nextFrame = StackLayers(emptyList(), back, pane = emptyList(), left = memory)

        assertEquals(emptyList<StackEntry>(), layers.pushedUnderFrame)
        assertEquals(emptyList<StackEntry>(), nextFrame.pushedUnderFrame)
    }

    @Test
    fun `a detail narrowed off the pane leaves as a pushed screen`() {
        val memory = PaneMemory().apply { update(listOf(detail), pane = listOf(detail), leaving = null) }
        // Narrowed: still on the stack, out of the pane.
        memory.update(listOf(detail), pane = emptyList(), leaving = null)

        val layers = StackLayers(emptyList(), Motion(Transition.None, leavingPushed = detail), left = memory)

        assertEquals(listOf(detail), layers.pushedUnderFrame)
    }
}
