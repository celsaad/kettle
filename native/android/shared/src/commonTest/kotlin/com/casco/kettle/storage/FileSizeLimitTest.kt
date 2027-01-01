package com.casco.kettle.storage

import com.casco.kettle.domain.SessionFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** A file past what any read takes: refused by its size, since reading it could exhaust the heap. */
class FileSizeLimitTest : TempDirTest() {
    private val file get() = dir.resolve("a.yaml")

    private val tooLarge by lazy { "x".repeat(MAX_FILE_BYTES.toInt() + 1) }

    @Test
    fun `a file is read up to the limit and refused a byte past it`() {
        file.writeText(tooLarge.dropLast(1))
        assertEquals(MAX_FILE_BYTES, readText(file.path).length.toLong())

        file.writeText(tooLarge)
        val refusal = assertFailsWith<FileTooLargeException> { readText(file.path) }
        assertEquals("a.yaml (too large: ${MAX_FILE_BYTES + 1} bytes)", refusal.message)
    }

    /** Named as one the parser refuses is, not skipped as one deleted since the listing. */
    @Test
    fun `one in the log is named among its errors and the rest are read`() {
        file.writeText(tooLarge)
        dir.resolve("b.yaml").writeText(
            "version: 1\nid: b\nworkout: w\nstarted_at: 2026-10-01T08:00:00.000Z\nended_at: null\nentries: []\n",
        )

        val log = readSessionLog(dir.path)

        assertEquals(listOf("b"), log.sessions.map { it.id })
        assertEquals(listOf("a.yaml (invalidYaml): ${MAX_FILE_BYTES + 1} bytes is more than Kettle reads"), log.errors)
    }

    /** What the parser's own cap made of them, when they were read: never a read to try again. */
    @Test
    fun `each other file reads as one the parser refuses`() {
        file.writeText(tooLarge)

        assertEquals(SessionFile.Corrupt, readSessionFile(file.path))
        assertNull(readLibrary(file.path))
        assertNull(readLibraryToChange(file.path))
        assertNull(readPreferences(file.path))
    }
}
