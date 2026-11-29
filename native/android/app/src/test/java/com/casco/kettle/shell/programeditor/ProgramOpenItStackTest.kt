package com.casco.kettle.shell.programeditor

import androidx.compose.material3.Text
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.Program
import com.casco.kettle.domain.ProgramWeek
import com.casco.kettle.shell.files.FakeStoredFiles
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.nav.Destination
import com.casco.kettle.shell.nav.Navigator
import com.casco.kettle.shell.nav.Route
import com.casco.kettle.shell.nav.shellRule
import com.casco.kettle.shell.nav.showShell
import com.casco.kettle.shell.nav.standInName
import com.casco.kettle.shell.programdetail.PROGRAM_ID_PARAM
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * "Open it" through the real program editors in the real shell (#569), where it opens the taken name's
 * Program detail, not its editor: each program's editor is open over its detail, each renamed to the
 * other's name. The second "Open it" goes back down to the first program's editor, the higher of its two
 * screens, so that draft stays; landing on its detail would close the editor and lose it. In `pt`, so
 * what's tapped and asked is the translated text.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-w400dp-h4000dp")
class ProgramOpenItStackTest {
    @get:Rule
    val compose = shellRule()

    private val navigator = Navigator()
    private val files = Files()
    private val latest =
        LatestFiles(files, CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined).apply { reread() }

    private fun show() =
        compose.showShell(navigator, latest) { route ->
            if (route.destination == Destination.ProgramEditor) {
                ProgramEditorRoute(route.params)
            } else {
                Text(standInName(route))
            }
        }

    private fun go(move: Navigator.() -> Unit) {
        compose.runOnUiThread { navigator.move() }
        compose.waitForIdle()
    }

    private fun press(label: String) =
        compose
            .onNode(hasText(label) and isButton and !hasAnyAncestor(isDialog()))
            .performScrollTo()
            .performClick()

    /** The top editor's name: a covered one is out of the semantics tree. */
    private fun typeName(text: String) =
        compose.onNode(hasContentDescription("Nome") and hasSetTextAction()).performTextReplacement(text)

    @Test
    fun `open it to a program whose editor is open over its detail goes back down to that editor`() {
        show()
        go {
            push(detailOf("base"))
            push(editorOf("base"))
        }
        val kept = navigator.entries

        typeName("Other")
        press("Salvar")
        press("Abrir")
        assertEquals(listOf(detailOf("base"), editorOf("base"), detailOf("other")), navigator.sheets)
        go { push(editorOf("other")) }

        typeName("Base")
        press("Salvar")
        press("Abrir")
        // Named: only Other's editor holds something the return would lose.
        compose.onNode(hasText("Descartar as alterações em Other?") and hasAnyAncestor(isDialog())).assertExists()
        compose.onNode(hasText("Descartar") and hasAnyAncestor(isDialog())).performClick()
        compose.waitForIdle()

        assertEquals(kept, navigator.entries)
        // Base's editor, its own draft still in it, and nothing written by either.
        compose.onNode(hasText("Other") and hasSetTextAction()).assertExists()
        assertEquals(emptyList<Library>(), files.written)
    }

    private class Files : FakeStoredFiles() {
        val written = mutableListOf<Library>()

        override fun library() =
            Library(
                1,
                listOf(pullUps, dips, rows),
                listOf(pushDay, pullDay),
                listOf(base(), Program("other", "Other", listOf(ProgramWeek.Training(1, workoutId = "pull-day")))),
            )

        override fun writeLibrary(library: Library) {
            written += library
        }
    }

    private companion object {
        val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

        fun detailOf(id: String) = Route(Destination.ProgramDetail, mapOf(PROGRAM_ID_PARAM to id))

        fun editorOf(id: String) = Route(Destination.ProgramEditor, mapOf("id" to id))
    }
}
