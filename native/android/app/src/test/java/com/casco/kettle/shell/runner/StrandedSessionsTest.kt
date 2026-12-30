package com.casco.kettle.shell.runner

import com.casco.kettle.domain.ParseResult
import com.casco.kettle.domain.RunnerRecovery
import com.casco.kettle.domain.Session
import com.casco.kettle.domain.encodeRunnerSnapshot
import com.casco.kettle.domain.isoInstant
import com.casco.kettle.domain.parseSessionYaml
import com.casco.kettle.domain.serializeSessionYaml
import com.casco.kettle.storage.writeSessionFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What RN's runner left running, ended once as the update installs (#308). Robolectric for `Log`. */
@RunWith(RobolectricTestRunner::class)
class StrandedSessionsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val stateDir by lazy { folder.root.resolve("runner") }
    private val sessions by lazy { folder.root.resolve("sessions") }

    private val start = started(PULLUPS).state

    /** A session the process died under: its file and its state file, both as the service left them. */
    private fun killed(
        session: Session = start.session,
        state: String = encodeRunnerSnapshot(start.snapshot.copy(sessionId = session.id)),
    ) {
        writeSessionFile(sessions.path, session)
        stateDir.mkdirs()
        stateDir.resolve("${session.id}.json").writeText(state)
    }

    private fun find() = findRunnerRecovery(stateDir.path, sessions.path, NO_LOG)

    private val swept by lazy { folder.root.resolve("rn-sessions-swept") }

    private fun endedAt(id: String) =
        (parseSessionYaml(sessions.resolve("$id.yaml").readText()) as ParseResult.Ok).value.endedAt

    /** The update past RN's runner (#308): what it left running is ended once, and never again. */
    @Test
    fun `ends a session RN's runner left running, at its last write, once per install`() {
        val rn = start.session.copy(id = "rn", endedAt = null)
        writeSessionFile(sessions.path, rn)
        sessions.resolve("rn.yaml").setLastModified(T0 + 120_000)

        sweepStrandedSessions(stateDir, sessions, swept)

        assertEquals(isoInstant(T0 + 120_000), endedAt("rn"))
        // Done for good: one left unfinished later is the native runner's prompt's, not this sweep's.
        writeSessionFile(sessions.path, rn.copy(id = "later"))
        sweepStrandedSessions(stateDir, sessions, swept)
        assertNull(endedAt("later"))
    }

    @Test
    fun `leaves a session the native runner's state file names for its prompt`() {
        killed()

        sweepStrandedSessions(stateDir, sessions, swept)

        assertNull(endedAt(start.session.id))
        assertTrue(find()?.recovery is RunnerRecovery.Prompt)
    }

    /** A read that failed may be a stranded session that reads next time, so the sweep stays due. */
    @Test
    fun `stays due after a session file it couldn't read, ending the rest meanwhile`() {
        writeSessionFile(sessions.path, start.session.copy(id = "rn", endedAt = null))
        // A directory where a file should be: reading it fails with an IOException, as a bad disk does.
        sessions.resolve("bad.yaml").mkdirs()

        sweepStrandedSessions(stateDir, sessions, swept)

        assertTrue(endedAt("rn") != null)
        assertFalse(swept.exists())
    }

    /** A stamp the disk refused leaves the session running, and the next launch tries it again. */
    @Test
    fun `stays due after a refused write, and ends the session once the disk takes it`() {
        writeSessionFile(sessions.path, start.session.copy(id = "rn", endedAt = null))
        sessions.setWritable(false)
        try {
            sweepStrandedSessions(stateDir, sessions, swept)

            assertNull(endedAt("rn"))
            assertFalse(swept.exists())
        } finally {
            sessions.setWritable(true)
        }

        sweepStrandedSessions(stateDir, sessions, swept)

        assertTrue(endedAt("rn") != null)
        assertTrue(swept.exists())
    }

    // An id the log can't name a file by never stamps: it is passed over, so the sessions beside it are
    // still ended and the sweep is done, rather than giving up at it on every launch.
    @Test
    fun `passes over a session whose id names no file in the log, ending the rest`() {
        sessions.mkdirs()
        val library = folder.root.resolve("exercises.yaml").apply { writeText("library") }
        val hostile = start.session.copy(id = "../exercises", endedAt = null)
        sessions.resolve("hostile.yaml").writeText(serializeSessionYaml(hostile))
        writeSessionFile(sessions.path, start.session.copy(id = "rn", endedAt = null))

        sweepStrandedSessions(stateDir, sessions, swept)

        assertTrue(endedAt("rn") != null)
        assertEquals("library", library.readText())
        assertTrue(swept.exists())
    }
}
