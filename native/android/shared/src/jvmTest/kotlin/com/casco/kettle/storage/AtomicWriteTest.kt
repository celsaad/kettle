package com.casco.kettle.storage

import com.casco.kettle.domain.RepsSetLog
import com.casco.kettle.domain.Session
import com.casco.kettle.domain.SessionEntry
import com.casco.kettle.domain.serializeSessionYaml
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException

/** The JVM's atomic write a step at a time, through the seams it keeps for this. */
class AtomicWriteTest {
    @TempDir
    lateinit var dir: File

    private fun session(reps: Long) =
        Session(
            1,
            "2026-07-29-a",
            "leg-day",
            null,
            null,
            null,
            "2026-07-29T09:00:00.000Z",
            "2026-07-29T10:00:00.000Z",
            listOf(
                SessionEntry.Reps("back-squat", listOf(RepsSetLog(reps = reps, weightKg = 60.0, restTakenSec = 90.0))),
            ),
        )

    private val fileName = "${session(0).id}.yaml"

    private fun write(
        reps: Long,
        beforeRename: () -> Unit = {},
        syncDirectory: (File) -> Unit = {},
    ) = writeAtomically(
        dir.resolve(fileName),
        serializeSessionYaml(session(reps)),
        beforeRename,
        syncDirectory,
    )

    /** What RN's create-then-write couldn't promise (#333): stopped short, the log reads as it was. */
    @Test
    fun `stopped between the write and the rename, leaves the last file whole and no empty one`() {
        writeSessionFile(dir.path, session(8))

        assertThrows<IOException> { write(7, beforeRename = { throw IOException("killed") }) }

        assertEquals(listOf(session(8)), readSessionLog(dir.path).sessions)
        assertEquals(listOf(fileName), dir.list()?.toList())
    }

    @Test
    fun `syncs the directory once the rename has landed`() {
        val synced = mutableListOf<File>()

        write(7, syncDirectory = { folder ->
            assertTrue(folder.resolve(fileName).exists())
            synced += folder
        })

        assertEquals(listOf(dir), synced)
    }

    /** Best effort: the file is already renamed into place, so a sync that can't run loses nothing. */
    @Test
    fun `lands the write when the directory can't be synced, or the platform has no way to`() {
        listOf(
            IOException("refused"),
            SecurityException(),
            UnsupportedOperationException(),
        ).forEachIndexed { i, failure ->
            write(i.toLong(), syncDirectory = { throw failure })

            assertEquals(listOf(session(i.toLong())), readSessionLog(dir.path).sessions)
        }
    }
}
