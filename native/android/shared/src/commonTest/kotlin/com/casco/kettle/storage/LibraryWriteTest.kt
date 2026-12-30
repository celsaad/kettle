package com.casco.kettle.storage

import com.casco.kettle.domain.Exercise
import com.casco.kettle.domain.ExerciseConfig
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.MAX_YAML_CODE_POINTS
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** The exercise editor's write (#241): the library file, replaced whole or not at all. */
class LibraryWriteTest : TempDirTest() {
    private val file get() = dir.resolve("exercises.yaml")

    private fun library(sets: Long) =
        Library(
            1,
            listOf(
                Exercise(
                    "bench",
                    "Bench",
                    ExerciseConfig.Reps(sets = sets, targetRepsMin = 5, targetWeightKg = 102.06, restSec = 120.0),
                ),
            ),
            emptyList(),
            emptyList(),
        )

    @Test
    fun `replaces the library with one that reads back as the library written`() {
        writeLibraryFile(file.path, library(5))

        writeLibraryFile(file.path, library(6))

        assertEquals(library(6), readLibrary(file.path))
        assertEquals(listOf("exercises.yaml"), dir.list())
    }

    @Test
    fun `throws when the disk refuses and leaves the last library whole`() {
        writeLibraryFile(file.path, library(5))
        dir.setWritable(false)
        try {
            assertFailsWith<IOException> { writeLibraryFile(file.path, library(6)) }
        } finally {
            dir.setWritable(true)
        }

        assertEquals(library(5), readLibrary(file.path))
    }

    // Past the parser's cap the next launch would quarantine the whole library: an import into one
    // already near it, or several, would have taken it there with no word at the time.
    @Test
    fun `refuses a library the parser couldn't read back and leaves the last one whole`() {
        writeLibraryFile(file.path, library(5))
        val huge =
            library(5).let {
                it.copy(
                    exercises =
                        it.exercises.map { e ->
                            e.copy(notes = "x".repeat(MAX_YAML_CODE_POINTS))
                        },
                )
            }

        assertFailsWith<IOException> { writeLibraryFile(file.path, huge) }

        assertEquals(library(5), readLibrary(file.path))
        assertEquals(listOf("exercises.yaml"), dir.list())
    }
}
