package com.casco.kettle.shell.exerciseeditor

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.Exercise
import com.casco.kettle.domain.ExerciseConfig
import com.casco.kettle.domain.Library
import com.casco.kettle.shell.files.FakeStoredFiles
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.theme.KettleTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The editor's "Next exercise" (#715): what it offers, what Save writes, and a refusal when the library
 * changed under it. In `pt`, as [ExerciseEditorScreenTest] is. The rules themselves are `:shared`'s
 * (`LadderTest`); these cover the wiring.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt")
class ExerciseEditorLadderTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var latest: LatestFiles

    private fun show(
        id: String,
        files: Files,
    ) {
        latest =
            LatestFiles(files, CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined).apply { reread() }
        compose.setContent {
            KettleTheme(darkTheme = false) {
                ExerciseEditorScreen(id, latest, ExerciseEditorActions(close = {}, open = {}))
            }
        }
    }

    private fun button(text: String) = compose.onNode(hasText(text) and isButton)

    private fun choice(text: String) = compose.onNode(hasText(text) and isRadio)

    private val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
    private val isRadio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
    private val expandable = SemanticsMatcher.keyIsDefined(SemanticsActions.Expand)

    @Test
    fun `offers the same type less what leads back here, and Save writes the pick`() {
        val files = Files()
        show("push-up", files)

        button("Nenhum")
            .performScrollTo()
            .assert(expandable)
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        choice("Nenhum").assertIsSelected()
        choice("Diamante").assertHeightIsAtLeast(48.dp)
        // A hold isn't a rung of a reps ladder, and the incline push-up already leads here: a loop.
        choice("Prancha").assertDoesNotExist()
        choice("Flexão inclinada").assertDoesNotExist()
        choice("Diamante").performScrollTo().performClick()
        button("Salvar").performClick()

        assertEquals(
            "diamond",
            files.written
                .single()
                .exercises
                .first { it.id == "push-up" }
                .next,
        )
    }

    /** TalkBack heard "None, button, collapsed", with no word of which choice it was (#724). */
    @Test
    fun `the picker is named by its label, and says the pick as its state`() {
        show("push-up", Files(pushUp.copy(next = "diamond")))

        compose
            .onNode(hasContentDescription("Próximo exercício (opcional)") and isButton)
            .performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Diamante"))
            .assert(expandable)
    }

    @Test
    fun `None clears a link`() {
        val files = Files(pushUp.copy(next = "diamond"))
        show("push-up", files)

        button("Diamante").performScrollTo().performClick()
        choice("Nenhum").performScrollTo().performClick()
        button("Salvar").performClick()

        assertEquals(
            null,
            files.written
                .single()
                .exercises
                .first { it.id == "push-up" }
                .next,
        )
    }

    /** A link to nothing is ignored, as detail and the runner ignore it: not shown, and no refusal. */
    @Test
    fun `a link to nothing shows as None and doesn't refuse an unrelated Save`() {
        val files = Files(pushUp.copy(next = "gone"))
        show("push-up", files)

        button("Nenhum").performScrollTo()
        compose.onNodeWithText("gone").assertDoesNotExist()
        compose.onNode(hasSetTextAction() and hasText("Flexão")).performTextReplacement("Flexão padrão")
        button("Salvar").performClick()

        val saved =
            files.written
                .single()
                .exercises
                .first { it.id == "push-up" }
        assertEquals("Flexão padrão" to null, saved.name to saved.next)
    }

    /** The picker read the library as it was; Save reads it as it is, and a loop made since is refused. */
    @Test
    fun `refuses a pick that a change behind the editor made into a loop`() {
        val files = Files()
        show("push-up", files)
        button("Nenhum").performScrollTo().performClick()
        choice("Diamante").performScrollTo().performClick()

        files.rewrite { library ->
            library.copy(
                exercises =
                    library.exercises.map {
                        if (it.id ==
                            "diamond"
                        ) {
                            it.copy(next = "push-up")
                        } else {
                            it
                        }
                    },
            )
        }
        latest.reread()
        button("Salvar").performClick()

        compose.onNodeWithText("Esse próximo exercício não pode mais vir depois deste. Escolha outro.").assertExists()
        assertEquals(emptyList<Library>(), files.written)
    }

    private class Files(
        pushUp: Exercise = ExerciseEditorLadderTest.pushUp,
    ) : FakeStoredFiles() {
        private var library = Library(1, listOf(incline, pushUp, diamond, plank), emptyList(), emptyList())
        val written = mutableListOf<Library>()

        override fun library() = library

        fun rewrite(change: (Library) -> Library) {
            library = change(library)
        }

        override fun writeLibrary(library: Library) {
            written += library
            this.library = library
        }
    }

    private companion object {
        val pushUp = Exercise("push-up", "Flexão", ExerciseConfig.Reps(3, 5, 8, restSec = 90.0))
        val incline =
            Exercise("incline", "Flexão inclinada", ExerciseConfig.Reps(3, 5, 8, restSec = 90.0), next = "push-up")
        val diamond = Exercise("diamond", "Diamante", ExerciseConfig.Reps(3, 5, 8, restSec = 90.0))
        val plank = Exercise("plank", "Prancha", ExerciseConfig.TimedHold(3, 20.0, 40.0, 60.0))
    }
}
