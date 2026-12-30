package com.casco.kettle.storage

import com.casco.kettle.domain.SessionFile
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Clock

/** One session's file as the recovery at launch reads it (#307), each way it can be. */
class SessionFileReadTest : TempDirTest() {
    private val file = dir.resolve("a.yaml")

    /** Whole milliseconds since the epoch on both platforms: a Finish Only ends the session at this. */
    @Test
    fun `reads the session and when its file was last written`() {
        file.writeText(
            "version: 1\nid: a\nworkout: w\nstarted_at: 2026-10-01T08:00:00.000Z\nended_at: null\nentries: []\n",
        )

        val read = assertIs<SessionFile.Read>(readSessionFile(file.path))
        assertEquals("a", read.session.id)
        val awayMs = abs(Clock.System.now().toEpochMilliseconds() - read.modifiedAt)
        assertTrue(awayMs < 60_000, "last written $awayMs ms from now")
    }

    @Test
    fun `tells a missing file from one that isn't a session and one that can't be read`() {
        assertEquals(SessionFile.Absent, readSessionFile(file.path))
        file.writeText("version: 1\nid: wrong\n")
        assertEquals(SessionFile.Corrupt, readSessionFile(file.path))
        // A directory in its place is there, and reading it fails.
        dir.resolve("b.yaml").mkdirs()
        assertEquals(SessionFile.Unreadable, readSessionFile(dir.resolve("b.yaml").path))
    }
}
