package com.casco.kettle.shell.nav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What [Navigator.back] asks before it closes a screen with unsaved changes (#766); the rest is [NavigatorTest]'s. */
class NavigatorBackTest {
    private val navigator = Navigator()
    private val settings = Route(Destination.Settings)
    private val support = Route(Destination.Support)
    private val import = Route(Destination.Import)
    private val editor = Route(Destination.ExerciseEditor, mapOf("id" to "pushups"))

    /** A dirty Push-ups editor over Settings, for a back to be asked about. */
    private fun dirtyOverSettings(): StackEntry {
        navigator.push(settings)
        navigator.push(editor)
        return navigator.entries.last().also { navigator.watchUnsaved(it.id) { Unsaved("Pushups") } }
    }

    /** #766: taken, so the app doesn't leave, but held until the answer; then one screen goes, not two. */
    @Test
    fun `back off unsaved changes waits for discard`() {
        val dirty = dirtyOverSettings()

        assertTrue(navigator.back())
        assertEquals(HeldBack(dirty, "Pushups"), navigator.confirming)
        assertEquals(dirty, navigator.entries.last())

        navigator.keepEditing()
        assertNull(navigator.confirming)
        assertEquals(dirty, navigator.entries.last())

        navigator.back()
        navigator.discard()
        assertNull(navigator.confirming)
        assertEquals(listOf(settings), navigator.sheets)
    }

    /** Only the top goes, so a dirty editor under it isn't what a back asks about. */
    @Test
    fun `back asks nothing over a clean top, or a dirty screen under it`() {
        dirtyOverSettings()
        navigator.push(support)
        navigator.watchUnsaved(navigator.entries.last().id) { null }

        navigator.back()

        assertNull(navigator.confirming)
        assertEquals(listOf(settings, editor), navigator.sheets)
    }

    /** A landed Save closes its editor, whose draft still differs from what it opened with (#766). */
    @Test
    fun `close asks nothing of its own unsaved changes`() {
        val dirty = dirtyOverSettings()

        navigator.close(dirty.id)

        assertNull(navigator.confirming)
        assertEquals(listOf(settings), navigator.sheets)
    }

    /** A Save in flight as back was pressed: it closes the editor, and the back doesn't take the next screen. */
    @Test
    fun `a held back whose editor closes itself goes no further`() {
        val dirty = dirtyOverSettings()
        navigator.back()

        navigator.close(dirty.id)

        assertNull(navigator.confirming)
        assertEquals(listOf(settings), navigator.sheets)
    }

    @Test
    fun `a held back is dropped once a link or the runner covers its editor`() {
        dirtyOverSettings()
        navigator.back()
        navigator.arrive(import)
        assertNull(navigator.confirming)
        assertEquals(listOf(settings, editor, import), navigator.sheets)

        navigator.back()
        navigator.back()
        assertTrue(navigator.confirming is HeldBack)
        navigator.openRunner(null)
        assertNull(navigator.confirming)
        navigator.closeRunner()
        assertEquals(listOf(settings, editor), navigator.sheets)
    }

    /** Something under the editor went, a write landing there: the question is still about the editor. */
    @Test
    fun `a held back still asks when a screen under it goes`() {
        val dirty = dirtyOverSettings()
        navigator.back()

        navigator.close(navigator.entries.first().id)

        assertEquals(HeldBack(dirty, "Pushups"), navigator.confirming)
    }
}
