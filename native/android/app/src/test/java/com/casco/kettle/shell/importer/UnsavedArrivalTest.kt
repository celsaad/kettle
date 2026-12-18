package com.casco.kettle.shell.importer

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.casco.kettle.domain.Library
import com.casco.kettle.shell.exerciseeditor.ExerciseEditorRoute
import com.casco.kettle.shell.files.FakeStoredFiles
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.nav.Destination
import com.casco.kettle.shell.nav.Navigator
import com.casco.kettle.shell.nav.Route
import com.casco.kettle.shell.nav.Tab
import com.casco.kettle.shell.nav.shellRule
import com.casco.kettle.shell.nav.showShell
import com.casco.kettle.shell.nav.standInName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A link or a share that would remove an editor with unsaved changes asks first (#569): a tab's link,
 * which clears the stack, and a link naming the editor's own destination while something covers it. The
 * real exercise editor in the real shell, so its dirty signal is the one the app sends. In `pt`, so a
 * hardcoded English string in the confirm fails.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt")
class UnsavedArrivalTest {
    @get:Rule
    val compose = shellRule()

    private val navigator = Navigator()
    private val opener = SharedOpener(navigator, SharedLibraryInbox())
    private val files = Files()
    private val latest =
        LatestFiles(files, CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined).apply { reread() }

    private fun showEditor() {
        compose.showShell(navigator, latest) { route ->
            when (route.destination) {
                Destination.ExerciseEditor -> ExerciseEditorRoute(route.params)
                else -> Text(standInName(route))
            }
        }
        go { push(Route(Destination.ExerciseEditor)) }
    }

    private fun go(move: Navigator.() -> Unit) {
        compose.runOnUiThread { navigator.move() }
        compose.waitForIdle()
    }

    private fun typeDraft() = compose.onNode(hasContentDescription(NAME)).performTextReplacement(DRAFT)

    private fun draftShown() = compose.onNode(hasContentDescription(NAME)).assertTextContains(DRAFT)

    private fun history() = go { arrive(Route.fromLink("kettle://history")!!) }

    private val confirm get() = compose.onNode(isDialog())

    private fun answer(label: String) {
        compose.onNode(hasText(label) and hasAnyAncestor(isDialog())).performClick()
        compose.waitForIdle()
    }

    @Test
    fun `a tab link over a dirty editor asks, and Keep editing leaves the draft where it was`() {
        showEditor()
        typeDraft()
        history()

        // The name the user typed, verbatim, in the Portuguese question.
        compose.onNode(hasText("Descartar as alterações em $DRAFT?") and hasAnyAncestor(isDialog())).assertExists()
        assertEquals(Tab.Today, navigator.tab)
        assertEquals(Destination.ExerciseEditor, navigator.sheet?.destination)

        answer("Continuar editando")

        confirm.assertDoesNotExist()
        assertEquals(Tab.Today, navigator.tab)
        assertEquals(Destination.ExerciseEditor, navigator.sheet?.destination)
        draftShown()
    }

    @Test
    fun `a tab link over a dirty editor lands on the tab once Discard is tapped`() {
        showEditor()
        typeDraft()
        history()

        answer("Descartar")

        confirm.assertDoesNotExist()
        assertTrue(navigator.sheets.isEmpty())
        assertEquals(Tab.Progress, navigator.tab)
        assertEquals(emptyList<Library>(), files.written)
    }

    // Text typed into the equipment field and never added is a change too (#634): closing would lose it.
    @Test
    fun `a tab link over equipment text never added asks`() {
        showEditor()
        compose
            .onNode(hasContentDescription("Adicionar equipamento…"))
            .performScrollTo()
            .performTextReplacement("Sled")
        history()

        confirm.assertExists()
        assertEquals(Destination.ExerciseEditor, navigator.sheet?.destination)
    }

    @Test
    fun `a tab link over a clean editor goes straight to the tab`() {
        showEditor()
        history()

        confirm.assertDoesNotExist()
        assertNull(navigator.confirming)
        assertTrue(navigator.sheets.isEmpty())
        assertEquals(Tab.Progress, navigator.tab)
    }

    /** Buried, the editor is still what the link removes: one screen of each destination (#569). */
    @Test
    fun `a link to a buried dirty editor's own destination asks first`() {
        showEditor()
        typeDraft()
        go { opener.open(SharedLibrary.Text("version: 1")) }
        assertEquals(Destination.Import, navigator.sheet?.destination)

        go { arrive(Route(Destination.ExerciseEditor, mapOf("id" to "pull-ups"))) }

        confirm.assertExists()
        assertEquals(
            listOf(Destination.ExerciseEditor, Destination.Import),
            navigator.sheets.map { it.destination },
        )
        answer("Continuar editando")
        go { back() }
        draftShown()
    }

    private class Files : FakeStoredFiles() {
        val written = mutableListOf<Library>()

        override fun library() = written.lastOrNull() ?: Library(1, emptyList(), emptyList(), emptyList())

        override fun writeLibrary(library: Library) {
            written += library
        }
    }

    private companion object {
        const val NAME = "Nome"
        const val DRAFT = "Swing com halter"
    }
}
