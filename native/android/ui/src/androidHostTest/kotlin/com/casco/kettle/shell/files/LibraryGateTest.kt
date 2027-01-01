package com.casco.kettle.shell.files

import com.casco.kettle.storage.readLibrary
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.coroutines.CoroutineContext

/** The launch's one job over the library. What it does to each kind of file is `PrepareLibraryTest`'s. */
class LibraryGateTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val paths by lazy { StoragePaths(folder.root.invariantSeparatorsPath) }
    private val logged = mutableListOf<String>()

    private val log =
        object : LibraryGateLog {
            override fun info(message: String) {
                logged += "info: $message"
            }

            override fun warn(message: String) {
                logged += "warn: $message"
            }

            override fun failed(
                message: String,
                error: Exception,
            ) {
                logged += "failed: $message"
            }
        }

    private fun gate(
        content: ContentFiles = repoContent,
        language: String = "en",
        io: CoroutineDispatcher = Dispatchers.Unconfined,
    ) = LibraryGate(paths, content, { language }, log, io)

    private fun names() = readLibrary(paths.library)?.workouts?.map { it.name }

    @Test
    fun `a first launch writes the seed in the device's language`() {
        runBlocking { gate(language = "pt-BR").prepared() }

        assertEquals(shippedContent.seed("pt-BR"), readLibrary(paths.library))
        assertEquals(listOf("info: No library yet; wrote the seed"), logged)
    }

    @Test
    fun `runs once, however many ask`() {
        val gate = gate()
        gate.start()
        folder.root.resolve("exercise-tracker/exercises.yaml").delete()

        gate.start()
        runBlocking { gate.prepared() }

        assertNull(names())
    }

    @Test
    fun `a read waits for the job, and starts it when nothing has`() =
        runBlocking {
            val io = Held()
            val gate = gate(io = io)

            val read =
                async {
                    gate.prepared()
                    names()
                }
            yield()
            assertFalse(read.isCompleted)
            io.run()

            assertTrue(read.await().orEmpty().isNotEmpty())
        }

    /** The job is the process's, not the first reader's: a screen gone mid-launch takes nothing with it. */
    @Test
    fun `a reader that goes away doesn't stop the job`() =
        runBlocking {
            val io = Held()
            val gate = gate(io = io)
            val gone = async { gate.prepared() }
            yield()

            gone.cancel()
            // Lets the reader hear it before the job runs.
            yield()
            io.run()
            // Timed, since a second job would wait on a dispatcher nothing runs again.
            withTimeout(5_000) { gate.prepared() }

            assertTrue(names().orEmpty().isNotEmpty())
        }

    @Test
    fun `a damaged library is set aside, and the log names the file it went to`() {
        val library = folder.root.resolve("exercise-tracker/exercises.yaml").apply { parentFile?.mkdirs() }
        library.writeText("exercises: [unclosed")

        runBlocking { gate().prepared() }

        val aside = library.parentFile!!.list()!!.single { it.startsWith("exercises.invalid-") }
        assertTrue(
            logged.single(),
            logged.single().startsWith("warn: exercises.yaml failed to parse (invalidYaml at line "),
        )
        assertTrue(logged.single(), logged.single().endsWith("; reseeded, the old file kept as $aside"))
    }

    /** It would rethrow on the main thread, before any screen, on every launch. */
    @Test
    fun `content that can't be read is logged, not thrown`() {
        val broken =
            object : ContentFiles {
                override fun read(path: String): String = error("no $path")

                override fun list(dir: String): List<String> = emptyList()
            }

        runBlocking { gate(content = broken).prepared() }

        assertNull(names())
        assertEquals(listOf("failed: Could not prepare the library"), logged)
    }

    /** Runs what it's given only when told to. */
    private class Held : CoroutineDispatcher() {
        private val blocks = mutableListOf<Runnable>()

        override fun dispatch(
            context: CoroutineContext,
            block: Runnable,
        ) {
            blocks += block
        }

        fun run() {
            while (blocks.isNotEmpty()) blocks.removeAt(0).run()
        }
    }
}
