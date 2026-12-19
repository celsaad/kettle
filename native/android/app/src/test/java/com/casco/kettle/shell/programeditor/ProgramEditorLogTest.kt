package com.casco.kettle.shell.programeditor

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.casco.kettle.domain.Program
import com.casco.kettle.domain.ProgramWeek
import com.casco.kettle.domain.Session
import com.casco.kettle.domain.Slot
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Save carrying the log along (#461): an edit that moves a slot's `(week, day)` rewrites the sessions
 * logged against it, after the program, so Today keeps the reader's place. In `pt`, on the shared
 * harness's faked files.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-w400dp-h4000dp")
class ProgramEditorLogTest : ProgramEditorHarness() {
    private val program =
        Program(
            "p",
            "P",
            listOf(
                ProgramWeek.Training(1, workoutId = "push-day"),
                ProgramWeek.Training(2, "A", "push-day"),
                ProgramWeek.Training(2, "B", "pull-day"),
                ProgramWeek.Training(3, workoutId = "pull-day"),
            ),
        )

    private fun session(
        id: String,
        week: Long?,
        day: String? = null,
        program: String? = "p",
    ) = Session(
        1,
        id,
        "push-day",
        program,
        week,
        day,
        "2026-11-0${id.last()}T10:00:00.000Z",
        "2026-11-0${id.last()}T11:00:00.000Z",
        emptyList(),
    )

    private val log =
        listOf(
            session("s1", 1),
            session("s2", 2, "A"),
            session("s3", 2, "B"),
            session("s4", 3),
            // Another program's week 2, and a plain workout: neither is this program's to move.
            session("s5", 2, "A", program = "q"),
            session("s6", null, program = null),
        )

    private fun Files.moved() = writtenSessions.associate { s -> s.id to s.programWeek?.let { Slot(it, s.programDay) } }

    private fun deleteWeek(number: Int) {
        press("Ações da semana $number")
        compose.onNodeWithText("Excluir semana").performClick()
    }

    @Test
    fun `moves the sessions of the weeks a delete renumbers and unplaces the deleted week's, after the program`() {
        val files = show("p", Files(programs = listOf(program), sessions = log))
        deleteWeek(1)

        press("Salvar")

        assertEquals(
            mapOf("s1" to null, "s2" to Slot(1, "A"), "s3" to Slot(1, "B"), "s4" to Slot(2, null)),
            files.moved(),
        )
        assertEquals("library", files.writes.first())
        assertEquals(1, closed)
        // The sheet closes on the program's write, before any session's: a long log never holds it up.
        assertEquals(listOf("library"), writesAtClose)
        assertEquals(emptyList<Int>(), notMoved)
    }

    /** A's sessions don't pass to the old B for taking A's label in the same edit: A's are unplaced. */
    @Test
    fun `unplaces a removed day's sessions though another day takes its label`() {
        val files = show("p", Files(programs = listOf(program), sessions = log))
        // Week 2 opens on its first day, A.
        press("Semana 2")
        press("Remover dia")
        compose.onNode(hasText("B") and isControl).performClick()
        type("Rótulo do dia", "A")

        press("Salvar")

        assertEquals(mapOf("s2" to null, "s3" to Slot(2, "A")), files.moved())
        assertEquals("p", files.writtenSessions.single { it.id == "s2" }.program)
    }

    @Test
    fun `moves a renamed day's sessions to the new label`() {
        val files = show("p", Files(programs = listOf(program), sessions = log))
        press("Semana 2")
        compose.onNode(hasText("B") and isControl).performClick()
        type("Rótulo do dia", "Puxar")

        press("Salvar")

        assertEquals(mapOf("s3" to Slot(2, "Puxar")), files.moved())
    }

    @Test
    fun `moves the sessions of a week moved up, both ways`() {
        val files = show("p", Files(programs = listOf(program), sessions = log))
        press("Ações da semana 3")
        compose.onNodeWithText("Mover para cima").performClick()

        press("Salvar")

        assertEquals(mapOf("s2" to Slot(3, "A"), "s3" to Slot(3, "B"), "s4" to Slot(2, null)), files.moved())
    }

    /**
     * Reckoned from the draft Save built the program from: a week deleted while the write lands is the
     * next edit's, and zipped with the saved weeks it would move sessions to weeks they were never in.
     */
    @Test
    fun `carries the log by the draft that was saved, not one edited while the write landed`() {
        val io = Steps()
        val files = show("p", Files(programs = listOf(program), sessions = log), io)
        press("Ações da semana 3")
        compose.onNodeWithText("Mover para cima").performClick()

        press("Salvar")
        deleteWeek(1)
        // The carry writes one session per step, so it runs until nothing more is queued.
        do {
            io.run()
            compose.waitForIdle()
        } while (!io.idle)

        assertEquals(mapOf("s2" to Slot(3, "A"), "s3" to Slot(3, "B"), "s4" to Slot(2, null)), files.moved())
    }

    /** The lone day becomes A as B is added, and what was logged against it goes with it. */
    @Test
    fun `moves a lone day's sessions to A as a second day is added`() {
        // Week 1 is the one the editor opens on.
        val files = show("p", Files(programs = listOf(program), sessions = log))
        press("+ Adicionar dia")

        press("Salvar")

        assertEquals(mapOf("s1" to Slot(1, "A")), files.moved())
    }

    @Test
    fun `writes no session for an edit that moves no slot`() {
        val files = show("p", Files(programs = listOf(program), sessions = log))
        type("Nome", "Renamed")

        press("Salvar")

        assertEquals(listOf("library"), files.writes)
    }

    /** No rollback: the program stands, the session that failed keeps its old pair, and the count is told. */
    @Test
    fun `keeps going past a session that fails, and reports how many did`() {
        val files = show("p", Files(programs = listOf(program), sessions = log)).apply { failingSessions = setOf("s3") }
        deleteWeek(1)

        press("Salvar")

        assertEquals(mapOf("s1" to null, "s2" to Slot(1, "A"), "s4" to Slot(2, null)), files.moved())
        assertEquals(1, files.written.size)
        assertEquals(1, closed)
        assertEquals(listOf(1), notMoved)
    }

    /** The runner would write its own copy back over the file, so it is told instead. */
    @Test
    fun `hands the running session's move to the runner rather than its file`() {
        runningId = "s4"
        val files = show("p", Files(programs = listOf(program), sessions = log))
        deleteWeek(1)

        press("Salvar")

        assertEquals(setOf("s1", "s2", "s3"), files.moved().keys)
        assertEquals(Slot(2, null), reslots.single().moves[Slot(3, null)])
        assertEquals("p", reslots.single().programId)
    }

    @Test
    fun `words the notice in the reader's language, a plural`() {
        val resources = ApplicationProvider.getApplicationContext<android.content.Context>().resources
        assertEquals(
            "Programa salvo, mas 1 sessão registrada não pôde acompanhar o dia. Ela mantém a semana e o dia antigos.",
            resources.sessionsNotMovedText(1),
        )
        assertEquals(
            "Programa salvo, mas 3 sessões registradas não puderam acompanhar o dia. " +
                "Elas mantêm a semana e o dia antigos.",
            resources.sessionsNotMovedText(3),
        )
    }
}
