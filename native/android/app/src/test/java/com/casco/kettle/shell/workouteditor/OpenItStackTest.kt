package com.casco.kettle.shell.workouteditor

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
import com.casco.kettle.domain.Workout
import com.casco.kettle.domain.WorkoutBlock
import com.casco.kettle.shell.files.FakeStoredFiles
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.nav.Destination
import com.casco.kettle.shell.nav.Navigator
import com.casco.kettle.shell.nav.Route
import com.casco.kettle.shell.nav.shellRule
import com.casco.kettle.shell.nav.showShell
import com.casco.kettle.shell.nav.standInName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * "Open it" through the real workout editors in the real shell (#569): two workouts each renamed to the
 * other's name, so each Save is refused and each "Open it" names the other. The second goes back down to
 * the first editor instead of opening a second editor of its workout over it, whose Save would overwrite
 * the first's. In `pt`, so what's tapped and asked is the translated text.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-w400dp-h4000dp")
class OpenItStackTest {
    @get:Rule
    val compose = shellRule()

    private val navigator = Navigator()
    private val files = Files()
    private val latest =
        LatestFiles(files, CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined).apply { reread() }

    private fun show() =
        compose.showShell(navigator, latest) { route ->
            if (route.destination ==
                Destination.WorkoutEditor
            ) {
                WorkoutEditorRoute(route.params)
            } else {
                Text(standInName(route))
            }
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
    fun `open it to a workout whose editor is under this one goes back down to that editor`() {
        show()
        compose.runOnUiThread { navigator.push(editorOf("push-day")) }
        compose.waitForIdle()
        val first = navigator.entries.single()

        typeName("Pull day")
        press("Salvar")
        press("Abrir")
        assertEquals(listOf(editorOf("push-day"), editorOf("pull-day")), navigator.sheets)

        typeName("Push day")
        press("Salvar")
        press("Abrir")
        // Pull day's editor holds its refused rename, which going back down would lose: asked first.
        compose.onNode(hasText("Descartar as alterações em Pull day?") and hasAnyAncestor(isDialog())).assertExists()
        compose.onNode(hasText("Descartar") and hasAnyAncestor(isDialog())).performClick()
        compose.waitForIdle()

        assertEquals(listOf(first), navigator.entries)
        // The first editor, its own draft still in it, and nothing written by either.
        compose.onNode(hasText("Pull day") and hasSetTextAction()).assertExists()
        assertEquals(emptyList<Library>(), files.written)
    }

    private class Files : FakeStoredFiles() {
        val written = mutableListOf<Library>()

        override fun library() =
            Library(
                1,
                listOf(pullUps, dips),
                listOf(pushDay(), Workout("pull-day", "Pull day", listOf(WorkoutBlock.ExerciseBlock("dips")))),
                emptyList(),
            )

        override fun writeLibrary(library: Library) {
            written += library
        }
    }

    private companion object {
        val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

        fun editorOf(id: String) = Route(Destination.WorkoutEditor, mapOf("id" to id))
    }
}
