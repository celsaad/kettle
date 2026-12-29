package com.casco.kettle.shell.files

import com.casco.kettle.domain.Library
import com.casco.kettle.domain.Workout
import com.casco.kettle.storage.LibraryTooLargeException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.Executor

/**
 * The editors' write gate (#612), on its own: one write in flight, nothing after a closing write has
 * landed, a refusal left open to retry, and the one follow-up queued behind a write that doesn't close.
 * Each write is the library's, through [libraryWriteOrRefusal], held mid-way on a stepped IO dispatcher
 * so a tap can land while it is in flight. The editors' suites keep only their own wiring of it.
 */
class EditorWritesTest {
    private val io = Steps()
    private val disk = Disk()
    private val scope = CoroutineScope(Dispatchers.Unconfined + Job())
    private val writes = EditorWrites<LibraryWriteRefusal>(scope)

    /** What each [done] was handed, in order, and whether the gate had closed by then. */
    private val done = mutableListOf<Pair<LibraryWriteRefusal?, Boolean>>()

    private fun library(name: String) = Library(1, emptyList(), listOf(Workout(name, name, emptyList())), emptyList())

    /** The taps [EditorWrites.whenFree] ran, which is where an editor's Save validates and clears its refusal. */
    private var ran = 0

    /** A tap that writes [name], through [EditorWrites.whenFree] as every editor's Save and Delete do. */
    private fun tap(
        name: String,
        closes: Boolean = true,
    ) = writes.whenFree {
        ran++
        write(name, closes)
    }

    /** [name]'s write, started on its own: the gate holds it even outside [EditorWrites.whenFree]. */
    private fun write(
        name: String,
        closes: Boolean = true,
    ) = writes.write(
        closes,
        write = {
            libraryWriteOrRefusal {
                withContext(
                    io.asCoroutineDispatcher(),
                ) { disk.writeLibrary(library(name)) }
            }
        },
    ) { done += it to writes.closed }

    private fun written() = disk.written.map { it.workouts.single().id }

    @Test
    fun `a single Save writes once`() {
        tap("save")
        io.run()

        assertEquals(listOf("save"), written())
        assertEquals(listOf<Pair<LibraryWriteRefusal?, Boolean>>(null to true), done)
    }

    @Test
    fun `a double tap while the write is in flight still writes once`() {
        tap("save")
        tap("save")
        io.run()

        assertEquals(listOf("save"), written())
        assertEquals(1, done.size)
    }

    @Test
    fun `a tap after the write landed is dropped`() {
        tap("save")
        io.run()
        tap("save")
        io.run()

        assertEquals(listOf("save"), written())
        assertEquals(1, done.size)
        // Not run at all: a Save run after the close would clear or set a refusal on a sheet that has gone.
        assertEquals(1, ran)
    }

    @Test
    fun `a write started on its own after a closing write landed writes nothing`() {
        write("delete")
        io.run()
        write("save")
        io.run()

        assertEquals(listOf("delete"), written())
        assertEquals(1, done.size)
    }

    @Test
    fun `a write started on its own while another is in flight writes nothing`() {
        write("quick-add", closes = false)
        write("save")
        io.run()

        assertEquals(listOf("quick-add"), written())
        assertEquals(1, done.size)
    }

    @Test
    fun `a refusal leaves the gate open, and a retry writes and closes`() {
        disk.failure = IOException("disk full")
        tap("save")
        io.run()
        assertFalse(writes.closed)

        disk.failure = null
        tap("save")
        io.run()

        assertEquals(listOf("save"), written())
        assertEquals(listOf(LibraryWriteRefusal.Disk("disk full") to false, null to true), done)
    }

    @Test
    fun `a Save after a landed Delete writes nothing`() {
        tap("delete")
        io.run()
        tap("save")
        io.run()

        assertEquals(listOf("delete"), written())
    }

    @Test
    fun `a Delete while a closing Save is landing is dropped`() {
        tap("save")
        tap("delete")
        io.run()

        assertEquals(listOf("save"), written())
        assertEquals(1, done.size)
    }

    @Test
    fun `a Save queued behind a write that doesn't close runs after it lands`() {
        tap("quick-add", closes = false)
        tap("save")
        io.run()

        assertEquals(listOf("quick-add", "save"), written())
        assertEquals(listOf<Pair<LibraryWriteRefusal?, Boolean>>(null to false, null to true), done)
    }

    @Test
    fun `that queued Save is dropped after a refusal`() {
        disk.failure = IOException("disk full")
        tap("quick-add", closes = false)
        tap("save")
        io.run()

        assertEquals(emptyList<String>(), written())
        assertEquals(listOf<Pair<LibraryWriteRefusal?, Boolean>>(LibraryWriteRefusal.Disk("disk full") to false), done)
        assertFalse(writes.closed)
    }

    @Test
    fun `a Delete queued behind a write that doesn't close runs after it lands`() {
        tap("quick-add", closes = false)
        tap("delete")
        io.run()

        assertEquals(listOf("quick-add", "delete"), written())
        assertTrue(writes.closed)
    }

    @Test
    fun `a TooLarge refusal reaches done`() {
        disk.failure = LibraryTooLargeException()
        tap("save")
        io.run()

        assertEquals(listOf<Pair<LibraryWriteRefusal?, Boolean>>(LibraryWriteRefusal.TooLarge to false), done)
    }

    @Test
    fun `a write survives the cancellation of its scope`() {
        tap("save")
        // The sheet closing cancels its composition's scope, as the write is still on its way to the disk.
        scope.cancel()
        io.run()

        assertEquals(listOf("save"), written())
        assertEquals(listOf<Pair<LibraryWriteRefusal?, Boolean>>(null to true), done)
    }

    @Test
    fun `a write launched just before its scope is cancelled still starts`() {
        val main = Steps()
        val cancelled = CoroutineScope(main.asCoroutineDispatcher() + Job())
        val gate = EditorWrites<LibraryWriteRefusal>(cancelled)
        gate.write(closes = true, write = { libraryWriteOrRefusal { disk.writeLibrary(library("save")) } }) {}
        // The tap's launch is still queued on the main thread when the sheet's close cancels the scope.
        cancelled.cancel()
        main.run()

        assertEquals(listOf("save"), written())
        assertTrue(gate.closed)
    }

    @Test
    fun `a tap while a suspending done runs waits until it has finished`() {
        val finishing = CompletableDeferred<Unit>()
        writes.write(
            closes = false,
            write = {
                libraryWriteOrRefusal {
                    withContext(
                        io.asCoroutineDispatcher(),
                    ) { disk.writeLibrary(library("quick-add")) }
                }
            },
        ) { finishing.await() }
        io.run()

        tap("save")
        io.run()
        assertEquals(listOf("quick-add"), written())

        finishing.complete(Unit)
        io.run()
        assertEquals(listOf("quick-add", "save"), written())
    }

    private class Disk : FakeStoredFiles() {
        val written = mutableListOf<Library>()

        /** Thrown by the next write, as a full disk would. */
        var failure: IOException? = null

        override fun writeLibrary(library: Library) {
            failure?.let { throw it }
            written += library
        }
    }

    /** A dispatcher that runs nothing until told to, so a tap can land while a write is held mid-way. */
    private class Steps : Executor {
        private val queued = ArrayDeque<Runnable>()

        override fun execute(task: Runnable) {
            queued += task
        }

        fun run() {
            while (queued.isNotEmpty()) queued.removeFirst().run()
        }
    }
}
