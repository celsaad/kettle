package com.casco.kettle.storage

import com.casco.kettle.domain.RepsSetLog
import com.casco.kettle.domain.Session
import com.casco.kettle.domain.SessionEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** The session editor's write (#239), and the runner's: the one file, replaced whole or not at all. */
class SessionWriteTest : TempDirTest() {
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

    @Test
    fun `replaces the session's file with one that reads back as the session written`() {
        writeSessionFile(dir.path, session(8))

        writeSessionFile(dir.path, session(7))

        assertEquals(listOf(session(7)), readSessionLog(dir.path).sessions)
    }

    @Test
    fun `names the file as RN does and leaves nothing else behind`() {
        writeSessionFile(dir.path, session(8))

        assertEquals(listOf("2026-07-29-a.yaml"), dir.list())
    }

    // The id is the file's content, which the schema only requires to be non-empty: `../exercises` named
    // the library, which editing that session, or the launch's sweep, would have written over.
    @Test
    fun `refuses an id that would name a file outside the folder and writes nothing`() {
        val sessions = dir.resolve("sessions").apply { mkdirs() }
        val library = dir.resolve("exercises.yaml").apply { writeText("library") }

        for (id in listOf("../exercises", "a/b", "..\\exercises", "/tmp/x", "a\u0000b")) {
            assertFailsWith<IOException> { writeSessionFile(sessions.path, session(8).copy(id = id)) }
        }

        assertEquals("library", library.readText())
        assertEquals(emptyList<String>(), sessions.list())
    }

    @Test
    fun `throws when the disk refuses and leaves the last file whole`() {
        writeSessionFile(dir.path, session(8))
        dir.setWritable(false)
        try {
            assertFailsWith<IOException> { writeSessionFile(dir.path, session(7)) }
        } finally {
            dir.setWritable(true)
        }

        assertEquals(listOf(session(8)), readSessionLog(dir.path).sessions)
    }

    @Test
    fun `deletes a session's file and nothing for one already gone`() {
        writeSessionFile(dir.path, session(8))

        deleteSessionFile(dir.path, session(8).id)
        deleteSessionFile(dir.path, session(8).id)

        assertEquals(emptyList(), dir.list())
    }

    @Test
    fun `throws when the disk refuses a delete and keeps the file`() {
        writeSessionFile(dir.path, session(8))
        dir.setWritable(false)
        try {
            assertFailsWith<IOException> { deleteSessionFile(dir.path, session(8).id) }
        } finally {
            dir.setWritable(true)
        }

        assertEquals(listOf(session(8)), readSessionLog(dir.path).sessions)
    }

    /** A kill skips the cleanup above, and leaves the `.partial`; the log never reads it as a session. */
    @Test
    fun `a partial a kill left behind isn't read as a session`() {
        writeSessionFile(dir.path, session(8))
        dir.resolve("2026-07-29-a.yaml.partial").writeText("")

        val log = readSessionLog(dir.path)

        assertEquals(listOf(session(8)), log.sessions)
        assertEquals(emptyList<Any>(), log.errors)
    }

    /** As much of the disk's refusal as every platform has: the rename's, over a folder. */
    @Test
    fun `leaves no partial behind when the rename is refused`() {
        dir.resolve("2026-07-29-a.yaml/occupied").mkdirs()

        assertFailsWith<IOException> { writeSessionFile(dir.path, session(8)) }

        assertEquals(listOf("2026-07-29-a.yaml"), dir.list())
    }

    @Test
    fun `makes the folder on the first write and keeps every character`() {
        val file = dir.resolve("a/b/notes.txt")
        val text = "agachamento é 💪 日本語\n".repeat(20_000)

        writeAtomically(file.path, text)

        assertEquals(text, file.readText())
    }
}
