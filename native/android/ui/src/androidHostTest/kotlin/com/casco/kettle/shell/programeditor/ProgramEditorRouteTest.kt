package com.casco.kettle.shell.programeditor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.Program
import com.casco.kettle.domain.ProgramWeek
import com.casco.kettle.domain.Reslot
import com.casco.kettle.domain.Session
import com.casco.kettle.domain.SessionLog
import com.casco.kettle.shell.files.FakeStoredFiles
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.nav.Destination
import com.casco.kettle.shell.nav.Navigator
import com.casco.kettle.shell.nav.Route
import com.casco.kettle.shell.nav.shellRule
import com.casco.kettle.shell.nav.showShell
import com.casco.kettle.shell.runner.LocalRunningSession
import com.casco.kettle.shell.runner.RunningSession
import com.casco.kettle.shell.system.LocalSystemActions
import com.casco.kettle.shell.system.SystemActions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

/** What the editor's route wires to the system, which `ProgramEditorLogTest` hears as a callback instead. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-w400dp-h4000dp")
class ProgramEditorRouteTest {
    @get:Rule
    val compose = shellRule()

    private val notices = mutableListOf<String>()

    /** The sheet has closed by the time the count is known, so the notice has to be the system's (#461). */
    @Test
    fun `a Save that couldn't move a session says so over the screen it closed onto`() {
        val navigator = Navigator()
        val latest = LatestFiles(Files, CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined)
        latest.reread()
        compose.showShell(navigator, latest) { route ->
            if (route.destination == Destination.ProgramEditor) {
                CompositionLocalProvider(
                    LocalSystemActions provides Notices(),
                    LocalRunningSession provides NoSession,
                ) {
                    ProgramEditorRoute(route.params)
                }
            }
        }
        compose.runOnUiThread { navigator.push(Route(Destination.ProgramEditor, mapOf("id" to "p"))) }
        compose.waitForIdle()

        compose.onNodeWithContentDescription("Ações da semana 1").performClick()
        compose.onNodeWithText("Excluir semana").performClick()
        compose.onNode(hasText("Salvar")).performClick()
        compose.waitForIdle()

        assertEquals(emptyList<Route>(), navigator.sheets)
        assertEquals(
            listOf(
                "Programa salvo, mas 1 sessão registrada não pôde acompanhar o dia. " +
                    "Ela mantém a semana e o dia antigos.",
            ),
            notices,
        )
    }

    private inner class Notices : SystemActions {
        override fun notify(words: String) {
            notices += words
        }

        override fun copy(text: String) = false

        override fun readClipboard(): String? = null

        override fun confirmCopy(words: String) = Unit

        override fun shareText(text: String) = false

        override fun openLink(url: String) = false
    }

    private object NoSession : RunningSession {
        override val id: String? = null
        override val ids = flowOf(null)

        override fun reslot(change: Reslot) = Unit

        override fun idleEndChanged() = Unit
    }

    /** One program of two weeks, a session logged in the second, and a disk that refuses the session's write. */
    private object Files : FakeStoredFiles() {
        override fun library() =
            Library(
                1,
                listOf(pullUps, dips, rows),
                listOf(pushDay, pullDay),
                listOf(Program("p", "P", listOf(1L, 2L).map { ProgramWeek.Training(it, workoutId = "push-day") })),
            )

        override fun sessionLog(): SessionLog {
            val at = "2026-11-02T10:00:00.000Z"
            return SessionLog(listOf(Session(1, "s", "push-day", "p", 2, null, at, at, emptyList())), emptyList())
        }

        override fun writeLibrary(library: Library) = Unit

        override fun writeSession(session: Session) = throw IOException("No space left on device")
    }
}
