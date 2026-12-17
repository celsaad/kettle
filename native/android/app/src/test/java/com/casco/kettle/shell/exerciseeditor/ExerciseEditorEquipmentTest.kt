package com.casco.kettle.shell.exerciseeditor

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.Exercise
import com.casco.kettle.domain.ExerciseConfig
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.MAX_EQUIPMENT_ITEMS
import com.casco.kettle.domain.SessionLog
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
 * The exercise editor's equipment field (#395), in `pt`, since an English assertion passes a hardcoded
 * English string. Each asserts on the library Save writes. What an add stores and the ceilings' own
 * cases are `:shared`'s (`EquipmentEditTest`); these cover the wiring and the a11y.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt")
class ExerciseEditorEquipmentTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(
        id: String?,
        files: Files,
    ) {
        val latest =
            LatestFiles(files, CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined).apply { reread() }
        compose.setContent {
            KettleTheme(darkTheme = false) {
                ExerciseEditorScreen(id, latest, ExerciseEditorActions(close = {}, open = {}))
            }
        }
    }

    private val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

    private fun typeEquipment(text: String) =
        compose
            .onNode(hasContentDescription("Adicionar equipamento…"))
            .performScrollTo()
            .performTextReplacement(text)

    private fun pressDone() = compose.onNode(hasContentDescription("Adicionar equipamento…")).performImeAction()

    /** A suggestion row, by its name: one button, reachable by TalkBack as the name it shows. */
    private fun pick(name: String) =
        compose
            .onNode(hasText(name, substring = true) and isButton)
            .performScrollTo()
            .performClick()

    private fun save() = compose.onNode(hasText("Salvar") and isButton).performClick()

    private fun Files.savedEquipment() =
        written
            .single()
            .exercises
            .single { it.id == "squat" }
            .equipment

    @Test
    fun `typing a Portuguese name suggests the known item, and Save stores its key`() {
        val files = Files(listOf(squat))
        show("squat", files)

        typeEquipment("Banc")
        compose.onNode(hasText("Banco") and hasText("Equipamento comum") and isButton).assertExists()
        pick("Banco")
        save()

        assertEquals(listOf("bench"), files.savedEquipment())
    }

    @Test
    fun `suggests one of the user's own items from another exercise, as spelled there`() {
        val files = Files(listOf(squat, squat.copy(id = "lunge", name = "Lunge", equipment = listOf("Barra da porta"))))
        show("squat", files)

        typeEquipment("porta")
        compose.onNode(hasText("Barra da porta") and hasText("Nos seus outros exercícios") and isButton).assertExists()
        pick("Barra da porta")
        save()

        assertEquals(listOf("Barra da porta"), files.savedEquipment())
    }

    @Test
    fun `stores free text as typed, trimmed, from Done or the last row`() {
        val files = Files(listOf(squat))
        show("squat", files)

        typeEquipment("  Foam Thing ")
        pressDone()
        typeEquipment("Pedra")
        pick("Adicionar “Pedra”")
        save()

        assertEquals(listOf("Foam Thing", "Pedra"), files.savedEquipment())
    }

    @Test
    fun `Done on a known item's Portuguese name stores its key, and beside it does nothing`() {
        val files = Files(listOf(squat))
        show("squat", files)

        typeEquipment("Halter")
        pressDone()
        typeEquipment("halter")
        compose.onNode(hasText("Adicionar “halter”", substring = true)).assertDoesNotExist()
        pressDone()
        save()

        assertEquals(listOf("dumbbell"), files.savedEquipment())
    }

    // The exercise's own items aren't "on your other exercises": removed, they come back as typed text.
    @Test
    fun `leaves the exercise being edited out of the user's own items`() {
        val files = Files(listOf(squat.copy(equipment = listOf("Door bar"))))
        show("squat", files)

        compose.onNode(hasContentDescription("Remover Door bar") and isButton).performScrollTo().performClick()
        typeEquipment("door")

        compose.onNodeWithText("Nos seus outros exercícios").assertDoesNotExist()
    }

    @Test
    fun `removes an item by its named control, a button of 44dp or more`() {
        val files = Files(listOf(squat.copy(equipment = listOf("dumbbell", "Sled"))))
        show("squat", files)

        compose
            .onNode(hasContentDescription("Remover Halter") and isButton)
            .performScrollTo()
            .assertHeightIsAtLeast(44.dp)
            .assertWidthIsAtLeast(44.dp)
            .performClick()
        save()

        assertEquals(listOf("Sled"), files.savedEquipment())
    }

    @Test
    fun `refuses a 21st item in words, and Save writes only the twenty`() {
        val twenty = (1..MAX_EQUIPMENT_ITEMS).map { "Item $it" }
        val files = Files(listOf(squat.copy(equipment = twenty)))
        show("squat", files)

        typeEquipment("Pedra")
        pressDone()
        compose.onNodeWithText("Um exercício pode listar no máximo 20 equipamentos.").assertExists()
        save()

        assertEquals(twenty, files.savedEquipment())
    }

    @Test
    fun `refuses a 61-character item in words, and Save writes none`() {
        val files = Files(listOf(squat))
        show("squat", files)

        typeEquipment("x".repeat(61))
        pressDone()
        compose.onNodeWithText("O nome de um equipamento pode ter no máximo 60 caracteres.").assertExists()
        save()

        assertEquals(emptyList<String>(), files.savedEquipment())
    }

    @Test
    fun `is optional, so a new exercise with none saves`() {
        val files = Files()
        show(null, files)

        compose.onNodeWithText("Equipamento · opcional").assertExists()
        compose.onNode(hasContentDescription("Nome")).performTextReplacement("Squat")
        save()

        assertEquals(
            emptyList<String>(),
            files.written
                .single()
                .exercises
                .single()
                .equipment,
        )
    }

    private class Files(
        exercises: List<Exercise> = emptyList(),
    ) : FakeStoredFiles() {
        private var library = Library(1, exercises, emptyList(), emptyList())
        val written = mutableListOf<Library>()

        override fun sessionLog() = SessionLog(emptyList(), emptyList())

        override fun library() = library

        override fun preferences() = null

        override fun writeLibrary(library: Library) {
            written += library
            this.library = library
        }
    }
}

private val squat = Exercise("squat", "Squat", ExerciseConfig.Reps(sets = 3, targetRepsMin = 8, restSec = 90.0))
