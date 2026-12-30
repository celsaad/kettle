package com.casco.kettle.shell.importer

import androidx.compose.material3.Text
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.RepsSetLog
import com.casco.kettle.domain.Session
import com.casco.kettle.domain.SessionEntry
import com.casco.kettle.domain.SessionLog
import com.casco.kettle.shell.files.FakeStoredFiles
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.nav.Destination
import com.casco.kettle.shell.nav.Navigator
import com.casco.kettle.shell.nav.Route
import com.casco.kettle.shell.nav.Tab
import com.casco.kettle.shell.nav.shellRule
import com.casco.kettle.shell.nav.showShell
import com.casco.kettle.shell.nav.standInName
import com.casco.kettle.shell.programeditor.ProgramEditorRoute
import com.casco.kettle.shell.programeditor.base
import com.casco.kettle.shell.programeditor.dips
import com.casco.kettle.shell.programeditor.pullUps
import com.casco.kettle.shell.programeditor.pushDay
import com.casco.kettle.shell.sessioneditor.SessionEditorRoute
import com.casco.kettle.shell.workouteditor.WorkoutEditorRoute
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Each editor's `UnsavedChanges` wiring (#569), through the real route in the real shell: opened and
 * left as it was, a tab's link goes straight there; changed, the link asks, naming what's edited. The
 * exercise editor's is `UnsavedArrivalTest`'s. In `pt`, so the question is the translated one. Tall, as the
 * editors' own tests are, so nothing tapped sits past a lazy list's end.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-w400dp-h4000dp")
class EditorUnsavedWiringTest {
    @get:Rule
    val compose = shellRule()

    private val navigator = Navigator()
    private val latest =
        LatestFiles(Files(), CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined).apply { reread() }

    private fun show() =
        compose.showShell(navigator, latest) { route ->
            when (route.destination) {
                Destination.WorkoutEditor -> WorkoutEditorRoute(route.params)
                Destination.ProgramEditor -> ProgramEditorRoute(route.params)
                Destination.SessionEditor -> SessionEditorRoute(route.params)
                else -> Text(standInName(route))
            }
        }

    private fun go(move: Navigator.() -> Unit) {
        compose.runOnUiThread { navigator.move() }
        compose.waitForIdle()
    }

    private fun history() = go { arrive(Route.fromLink("kettle://history")!!) }

    private fun press(label: String) =
        compose
            .onNode((hasText(label) or hasContentDescription(label)) and isButton)
            .performScrollTo()
            .performClick()

    private fun typeName(text: String) =
        compose.onAllNodes(hasContentDescription("Nome") and hasSetTextAction()).onFirst().performTextReplacement(text)

    private fun asked(title: String) = compose.onNode(hasText(title) and hasAnyAncestor(isDialog())).assertExists()

    /** Opened and left as it was, [editor] lets a tab's link through; then opened again for [change]. */
    private fun cleanThenDirty(
        editor: Route,
        change: () -> Unit,
    ) {
        show()
        go { push(editor) }
        history()
        compose.onNode(isDialog()).assertDoesNotExist()
        assertTrue(navigator.sheets.isEmpty())
        assertEquals(Tab.Progress, navigator.tab)

        go { push(editor) }
        change()
        history()
        assertEquals(listOf(editor), navigator.sheets)
    }

    @Test
    fun `the workout editor asks once its draft changed`() {
        cleanThenDirty(Route(Destination.WorkoutEditor, mapOf("id" to "push-day"))) { typeName("Push day 2") }
        asked("Descartar as alterações em Push day?")
    }

    /** What's typed into the quick-add isn't in the draft until it's created, and would go unasked. */
    @Test
    fun `the workout editor asks over a quick-add with something typed`() {
        cleanThenDirty(Route(Destination.WorkoutEditor, mapOf("id" to "push-day"))) {
            press("+ Adicionar exercício")
            press("+ Novo exercício")
            compose.onAllNodes(hasContentDescription("Nome") and hasSetTextAction()).onLast().performTextReplacement(
                "Ring Row",
            )
        }
        asked("Descartar as alterações em Push day?")
    }

    @Test
    fun `the program editor asks once its draft changed`() {
        cleanThenDirty(Route(Destination.ProgramEditor, mapOf("id" to "base"))) { typeName("Base 2") }
        asked("Descartar as alterações em Base?")
    }

    /** What's typed into an override isn't in the draft until it's confirmed, and would go unasked. */
    @Test
    fun `the program editor asks over an override with something typed`() {
        cleanThenDirty(Route(Destination.ProgramEditor, mapOf("id" to "base"))) {
            press("+ Adicionar alteração")
            press("Pull-ups")
            compose.onNode(hasContentDescription("Séries") and hasSetTextAction()).performTextReplacement("7")
        }
        asked("Descartar as alterações em Base?")
    }

    /** Unnamed: the workout's name would read as the workout being edited, not one session of it. */
    @Test
    fun `the session editor asks once a set changed, naming nothing`() {
        cleanThenDirty(Route(Destination.SessionEditor, mapOf("id" to "session-1"))) {
            compose
                .onNode(hasContentDescription("Série 2 · Reps", substring = true) and isButton)
                .performScrollTo()
                .performClick()
            compose
                .onNode(hasContentDescription("Série 2 · Reps") and hasSetTextAction())
                .performTextReplacement("7")
        }
        asked("Descartar as alterações não salvas?")
    }

    private class Files : FakeStoredFiles() {
        override fun library() = Library(1, listOf(pullUps, dips), listOf(pushDay), listOf(base()))

        override fun sessionLog() = SessionLog(listOf(session), emptyList())
    }

    private companion object {
        val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

        val session =
            Session(
                1,
                "session-1",
                "push-day",
                null,
                null,
                null,
                "2026-07-29T09:00:00.000Z",
                "2026-07-29T10:00:00.000Z",
                listOf(
                    SessionEntry.Reps(
                        "pull-ups",
                        listOf(
                            RepsSetLog(reps = 8, weightKg = null, rpe = null, restTakenSec = 90.0),
                            RepsSetLog(reps = 6, weightKg = null, rpe = null, restTakenSec = 90.0),
                        ),
                    ),
                ),
            )
    }
}
