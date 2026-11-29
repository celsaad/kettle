package com.casco.kettle.storage

import com.casco.kettle.domain.Library
import com.casco.kettle.domain.Session
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * The launch's slot repair carrying the log along (#461): a relabelled slot's sessions move to its
 * letter where the old pair named that slot alone, the rest of the log is left, and a session the disk
 * refuses is counted, not fatal. The labels themselves are the corpus's (`repair.yaml`).
 */
class PrepareLibrarySlotsTest {
    @TempDir
    lateinit var dir: File

    private val file get() = dir.resolve("exercises.yaml")
    private val sessions get() = dir.resolve("sessions").apply { mkdirs() }

    private fun prepare() =
        prepareLibrary(file, { Library(1, emptyList(), emptyList(), emptyList()) }, sessions = sessions)

    private fun library(weeks: String) =
        """
        |version: 1
        |exercises: []
        |workouts: [{ id: w, name: W, blocks: [] }]
        |programs: [{ id: p, name: P, weeks: [$weeks] }]
        """.trimMargin()

    private fun log(
        name: String,
        week: Long?,
        day: String?,
        program: String? = "p",
        id: String = name,
    ) = writeSessionFile(
        sessions,
        Session(1, id, "w", program, week, day, "2026-11-01T10:00:00.000Z", "2026-11-01T11:00:00.000Z", emptyList()),
    ).also { if (id != name) sessions.resolve("$id.yaml").renameTo(sessions.resolve("$name.yaml")) }

    private fun slotOf(name: String) =
        readSessionLog(sessions).sessions.single { it.id == name }.let { it.programWeek to it.programDay }

    /** The shape the old editor left: a lone day unlabelled, a second added as "Day 2". */
    @Test
    fun `moves a lone unlabelled day's sessions to the letter it was given`() {
        file.writeText(library("""{ week: 1, workout: w }, { week: 1, day: Day 2, workout: w }"""))
        log("s1", 1, null)
        log("s2", 1, "Day 2")
        log("s3", 1, null, program = "q")

        val prepared = prepare() as PreparedLibrary.Repaired

        assertEquals(1L to "A", slotOf("s1"))
        assertEquals(1L to "Day 2", slotOf("s2"))
        assertEquals(1L to null, slotOf("s3"))
        assertEquals(1 to 0, prepared.sessionsMoved to prepared.sessionsNotMoved)
    }

    /** An empty day and no day were one pair before the rule, so a session may hold either. */
    @Test
    fun `moves a session logged with an empty day too`() {
        file.writeText(library("""{ week: 1, day: "", workout: w }, { week: 1, day: B, workout: w }"""))
        log("s1", 1, "")

        prepare()

        assertEquals(1L to "A", slotOf("s1"))
    }

    /** " Mon " repeats "Mon" once trimmed, but was a pair of its own, so its sessions follow it. */
    @Test
    fun `moves a label that repeats another only once trimmed`() {
        file.writeText(library("""{ week: 1, day: Mon, workout: w }, { week: 1, day: " Mon ", workout: w }"""))
        log("s1", 1, "Mon")
        log("s2", 1, " Mon ")

        prepare()

        assertEquals(1L to "Mon", slotOf("s1"))
        assertEquals(1L to "A", slotOf("s2"))
    }

    /** Two slots that shared a label exactly can't say which one a session ran: the fallback's to place. */
    @Test
    fun `leaves the sessions of a label two slots shared`() {
        file.writeText(library("""{ week: 1, day: Mon, workout: w }, { week: 1, day: Mon, workout: w }"""))
        log("s1", 1, "Mon")

        val prepared = prepare() as PreparedLibrary.Repaired

        assertEquals(1L to "Mon", slotOf("s1"))
        assertEquals(0 to 0, prepared.sessionsMoved to prepared.sessionsNotMoved)
    }

    @Test
    fun `counts a session the disk refuses, and moves the rest`() {
        file.writeText(library("""{ week: 1, workout: w }, { week: 1, day: B, workout: w }"""))
        log("s1", 1, null)
        // Its file is "s2.yaml", but it writes to "blocked.yaml", which a directory holds.
        log("s2", 1, null, id = "blocked")
        sessions.resolve("blocked.yaml").mkdirs()

        val prepared = prepare() as PreparedLibrary.Repaired

        assertEquals(1L to "A", slotOf("s1"))
        assertEquals(1 to 1, prepared.sessionsMoved to prepared.sessionsNotMoved)
    }
}
