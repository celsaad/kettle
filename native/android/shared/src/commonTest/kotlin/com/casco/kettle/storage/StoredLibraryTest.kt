package com.casco.kettle.storage

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** The disk's side of reading `exercises.yaml`. */
class StoredLibraryTest : TempDirTest() {
    private val file get() = dir.resolve("exercises.yaml")

    @Test
    fun `the library is read from the file`() {
        file.writeText("version: 1\nexercises: []\nworkouts: [{ id: w, name: Push day, blocks: [] }]\nprograms: []\n")

        assertEquals(listOf("Push day"), readLibrary(file.path)?.workouts?.map { it.name })
    }

    /** Reading is only reading: seeding and repairing are prepareLibrary's. */
    @Test
    fun `no file or one the parser refuses is no library`() {
        assertNull(readLibrary(file.path))

        file.writeText("version: 1\nexercises: [\n")

        assertNull(readLibrary(file.path))
    }

    /** For a change (#610), a file that's missing or won't parse is null: one that can't be read throws. */
    @Test
    fun `a change's read tells a missing or unparseable file from one that can't be read`() {
        assertNull(readLibraryToChange(file.path))
        file.writeText("version: 1\nexercises: [\n")
        assertNull(readLibraryToChange(file.path))

        file.delete()
        file.mkdirs()
        assertFailsWith<IOException> { readLibraryToChange(file.path) }
    }
}
