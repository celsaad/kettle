package com.casco.kettle.shell.nav

import androidx.activity.BackEventCompat
import androidx.activity.ComponentDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import com.casco.kettle.domain.Library
import com.casco.kettle.shell.exerciseeditor.ExerciseEditorRoute
import com.casco.kettle.shell.files.FakeStoredFiles
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.files.LocalLatestFiles
import com.casco.kettle.shell.theme.KettleTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * Every way out of an editor with unsaved changes asks first (#766), and a sheet the hand had part way
 * comes back to rest under the question. The real exercise editor in the real shell; which of the editors
 * says it is dirty, and when, is `EditorUnsavedWiringTest`'s. In `pt`, so a hardcoded English string fails.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt")
class UnsavedCloseTest {
    @get:Rule
    val compose = shellRule()

    private val navigator = Navigator()
    private val files = Files()
    private val latest =
        LatestFiles(files, CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined).apply { reread() }

    private val screen: @Composable (Route) -> Unit = { route ->
        when (route.destination) {
            Destination.ExerciseEditor -> ExerciseEditorRoute(route.params)
            else -> Text(standInName(route))
        }
    }

    private fun showEditor() {
        compose.showShell(navigator, latest, screen = screen)
        openEditor()
    }

    private fun openEditor() {
        compose.runOnUiThread { navigator.push(Route(Destination.ExerciseEditor)) }
        compose.waitForIdle()
    }

    private fun typeDraft() = compose.onNode(hasContentDescription(NAME)).performTextReplacement(DRAFT)

    private val dispatcher get() = compose.activity.onBackPressedDispatcher

    private fun close() = compose.onNode(hasContentDescription("Fechar")).performClick()

    private fun systemBack() = compose.runOnUiThread { dispatcher.onBackPressed() }

    private fun gesture() {
        compose.runOnUiThread { dispatcher.dispatchOnBackStarted(backEvent(0f)) }
        compose.runOnUiThread { dispatcher.dispatchOnBackProgressed(backEvent(1f)) }
        compose.waitForIdle()
        assertTrue(navigator.motion.backScale.floatValue < 1f)
        systemBack()
    }

    private fun backEvent(progress: Float) = BackEventCompat(0f, 0f, progress, BackEventCompat.EDGE_LEFT)

    /** Past the quarter of the frame that closes it. */
    private fun drag() =
        compose.onNode(hasContentDescription(GRABBER)).performTouchInput {
            down(center)
            repeat(DRAG_STEPS) { moveBy(Offset(0f, navigator.motion.frame.offscreen * DRAG_TO / DRAG_STEPS)) }
            up()
        }

    private fun talkBackDismiss() =
        compose.onNode(hasContentDescription(GRABBER)).performSemanticsAction(SemanticsActions.Dismiss)

    private fun inDialog(text: String) = compose.onNode(hasText(text) and hasAnyAncestor(isDialog()))

    private fun answer(label: String) {
        inDialog(label).performClick()
        compose.waitForIdle()
    }

    private fun assertAsks() {
        compose.waitForIdle()
        // The name the user typed, verbatim, and what leaving costs, not what a link would have.
        inDialog("Descartar as alterações em $DRAFT?").assertExists()
        inDialog("Se você sair agora, suas alterações serão perdidas.").assertExists()
        assertEquals(Destination.ExerciseEditor, navigator.sheet?.destination)
        assertEquals("the drag", 0f, navigator.motion.dragY.floatValue)
        assertEquals("the shrink", 1f, navigator.motion.backScale.floatValue)
    }

    /** [leave] asks; Keep editing leaves the draft where it was; asked again, Discard closes the editor. */
    private fun asksKeepsAndDiscards(leave: () -> Unit) {
        typeDraft()

        leave()
        assertAsks()
        answer("Continuar editando")
        compose.onNode(isDialog()).assertDoesNotExist()
        compose.onNode(hasContentDescription(NAME)).assertTextContains(DRAFT)

        leave()
        assertAsks()
        answer("Descartar")
        assertClosedUnasked()
        assertEquals(emptyList<Library>(), files.written)
    }

    private fun assertClosedUnasked() {
        compose.waitForIdle()
        compose.onNode(isDialog()).assertDoesNotExist()
        assertTrue("sheets ${navigator.sheets}", navigator.sheets.isEmpty())
    }

    @Test
    fun `the close button asks`() {
        showEditor()
        asksKeepsAndDiscards(::close)
    }

    @Test
    fun `the system's back asks`() {
        showEditor()
        asksKeepsAndDiscards(::systemBack)
    }

    @Test
    fun `a predictive back asks`() {
        showEditor()
        asksKeepsAndDiscards(::gesture)
    }

    @Test
    fun `a grabber drag asks`() {
        showEditor()
        asksKeepsAndDiscards(::drag)
    }

    @Test
    fun `TalkBack's dismiss asks`() {
        showEditor()
        asksKeepsAndDiscards { talkBackDismiss() }
    }

    /** With no system back to go through, the shell goes back itself, and settles the sheet itself too. */
    @Test
    fun `a grabber drag asks where the app passes no system back`() {
        compose.setContent {
            CompositionLocalProvider(
                LocalLatestFiles provides latest,
                LocalSplashExit provides {},
                LocalNavigator provides navigator,
            ) {
                KettleTheme(darkTheme = false) {
                    ShellTestServices {
                        CompositionLocalProvider(LocalSystemBack provides null) { Shell(navigator, screen) }
                    }
                }
            }
        }
        openEditor()
        asksKeepsAndDiscards(::drag)
    }

    /** Back again, now off the question, takes the draft's side: a second press mustn't be a Discard. */
    @Test
    fun `back off the question keeps editing`() {
        showEditor()
        typeDraft()
        close()
        assertAsks()

        compose.runOnUiThread {
            (ShadowDialog.getLatestDialog() as ComponentDialog)
                .onBackPressedDispatcher
                .onBackPressed()
        }
        compose.waitForIdle()

        compose.onNode(isDialog()).assertDoesNotExist()
        compose.onNode(hasContentDescription(NAME)).assertTextContains(DRAFT)
    }

    @Test
    fun `an editor with nothing unsaved closes without asking, each way`() {
        showEditor()
        for (leave in listOf({ close() }, ::systemBack, ::gesture, { drag() })) {
            leave()
            assertClosedUnasked()
            openEditor()
        }
    }

    @Test
    fun `a Save that lands closes without asking`() {
        showEditor()
        typeDraft()

        compose.onNode(hasText("Salvar")).performClick()

        assertClosedUnasked()
        assertEquals(
            DRAFT,
            files.written
                .single()
                .exercises
                .single()
                .name,
        )
    }

    /**
     * The runner opening as the Save lands drops the close, so the editor is still there after it: saved, so
     * "your changes will be lost" would be false.
     */
    @Test
    fun `an editor already saved, left up by the runner, closes without asking`() {
        showEditor()
        typeDraft()
        files.onWrite = { navigator.openRunner(null) }
        compose.onNode(hasText("Salvar")).performClick()
        compose.waitForIdle()
        assertEquals(Destination.ExerciseEditor, navigator.sheet?.destination)
        compose.runOnUiThread { navigator.closeRunner() }
        compose.waitForIdle()

        systemBack()

        assertClosedUnasked()
    }

    private class Files : FakeStoredFiles() {
        var onWrite: () -> Unit = {}
        val written = mutableListOf<Library>()

        override fun library() = written.lastOrNull() ?: Library(1, emptyList(), emptyList(), emptyList())

        override fun writeLibrary(library: Library) {
            written += library
            onWrite()
        }
    }

    private companion object {
        const val NAME = "Nome"
        const val DRAFT = "Swing com halter"
        const val GRABBER = "Alça de arrastar"
        const val DRAG_STEPS = 10
        const val DRAG_TO = 0.4f
    }
}
