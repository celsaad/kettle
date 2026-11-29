package com.casco.kettle.shell.exerciseeditor

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.casco.kettle.domain.Exercise
import com.casco.kettle.domain.ExerciseConfig
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.Preferences
import com.casco.kettle.domain.ThemePreference
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.domain.Workout
import com.casco.kettle.domain.WorkoutBlock
import com.casco.kettle.shell.files.FakeStoredFiles
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.files.adoptTargetWeight
import com.casco.kettle.shell.theme.KettleTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The exercise editor's writes against a library that changed on the disk but isn't shown yet, as an
 * adopt's before its post (#610): each is applied to the library under the lock, and an adopt onto the
 * exercise being edited survives a Save that left the load alone.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt")
class ExerciseEditorLatestTest {
    @get:Rule
    val compose = createComposeRule()

    private var closed = 0

    private lateinit var latest: LatestFiles

    private fun show(
        id: String,
        files: Files,
    ) {
        latest =
            LatestFiles(files, CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined).apply { reread() }
        compose.setContent {
            KettleTheme(darkTheme = false) {
                ExerciseEditorScreen(id, latest, ExerciseEditorActions(close = { closed += 1 }, open = {}))
            }
        }
    }

    private fun type(
        name: String,
        text: String,
    ) = compose.onNode(hasContentDescription(name)).performScrollTo().performTextReplacement(text)

    private fun press(label: String) =
        compose
            .onNode((hasText(label) or hasContentDescription(label)) and isButton)
            .apply { if (label != "Salvar") performScrollTo() }
            .performClick()

    private fun ComposeContentTestRule.pressDialogButton(label: String) =
        onNode(hasText(label) and hasAnyAncestor(isDialog())).performClick()

    private val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

    /**
     * A workout that started using the exercise lands on the disk while the confirm is up, but isn't
     * shown, as an adopt's write before its post: the check under the library's lock still sees it, and
     * nothing is written.
     */
    @Test
    fun `checks again under the lock, against a library not yet shown`() {
        val files = Files(exercises = listOf(pullUps))
        show("pull-ups", files)

        press("Excluir exercício")
        files.rewrite { it.copy(workouts = listOf(pushDay(WorkoutBlock.ExerciseBlock("pull-ups")))) }
        compose.pressDialogButton("Excluir")

        assertEquals(emptyList<Library>(), files.written)
        assertEquals(0, closed)
        // The library the delete was refused against is shown, so the row says why.
        compose
            .onNode(
                hasText("Excluir exercício") and isButton,
            ).assert(hasStateDescription("Não dá para excluir enquanto for usado por Push day. Tire-o de lá primeiro."))
    }

    /**
     * An adopt onto the exercise being edited, landing while the sheet is up: a Save that left the
     * load as it opened keeps the adopted one (#610), rather than writing the opening 100 kg back.
     */
    @Test
    fun `a Save that left the load alone keeps an adopt onto the same exercise`() {
        val files = Files(exercises = listOf(benchPress))
        show("bench-press", files)

        press("Aumentar Séries")
        runBlocking { files.adoptTargetWeight("bench-press", 105.0) }
        press("Salvar")

        val saved =
            files.written
                .last()
                .exercises
                .single()
                .config as ExerciseConfig.Reps
        assertEquals(105.0, saved.targetWeightKg)
        assertEquals(6, saved.sets)
    }

    /** In pounds: 100 kg opened as 220.5 lb and left alone is still the opening load, so the adopt is kept. */
    @Test
    fun `a Save that left the load alone keeps an adopt, in pounds too`() {
        val files = Files(exercises = listOf(benchPress), preferences = imperial)
        show("bench-press", files)

        press("Aumentar Séries")
        runBlocking { files.adoptTargetWeight("bench-press", 105.0) }
        press("Salvar")

        assertEquals(105.0, files.savedKg())
    }

    /** A load typed in the form is the user's newer intent, and beats an adopt that raced it. */
    @Test
    fun `a load typed in the form beats a raced adopt`() {
        val files = Files(exercises = listOf(benchPress))
        show("bench-press", files)

        type("Peso (kg)", "110")
        runBlocking { files.adoptTargetWeight("bench-press", 105.0) }
        press("Salvar")

        assertEquals(110.0, files.savedKg())
    }

    /** The target load of the one exercise the last write saved. */
    private fun Files.savedKg() =
        (
            written
                .last()
                .exercises
                .single()
                .config as ExerciseConfig.Reps
        ).targetWeightKg

    /**
     * A write that landed on the disk before it was shown, an adopt before its post, is kept by Save
     * (#610): the edit is applied to the library under the lock, not to the copy on screen.
     */
    @Test
    fun `a Save keeps a write that landed behind the editor`() {
        val files = Files(exercises = listOf(pullUps))
        show("pull-ups", files)

        press("Aumentar Séries")
        files.rewrite { it.copy(workouts = listOf(pushDay(WorkoutBlock.ExerciseBlock("pull-ups")))) }
        press("Salvar")

        val written = files.written.single()
        assertEquals(listOf(pushDay(WorkoutBlock.ExerciseBlock("pull-ups"))), written.workouts)
        assertEquals(4, (written.exercises.single().config as ExerciseConfig.Reps).sets)
    }

    /** The runner's adopt itself, landing on another exercise while this one is being edited. */
    @Test
    fun `a Save keeps an adopt that raced it`() {
        val files = Files(exercises = listOf(pullUps, benchPress))
        show("pull-ups", files)

        press("Aumentar Séries")
        runBlocking { files.adoptTargetWeight("bench-press", 105.0) }
        press("Salvar")

        val saved =
            files.written
                .last()
                .exercises
                .associateBy { it.id }
        assertEquals(105.0, (saved.getValue("bench-press").config as ExerciseConfig.Reps).targetWeightKg)
        assertEquals(4, (saved.getValue("pull-ups").config as ExerciseConfig.Reps).sets)
    }

    private class Files(
        exercises: List<Exercise>,
        private val preferences: Preferences? = null,
    ) : FakeStoredFiles() {
        private var library = Library(1, exercises, emptyList(), emptyList())
        val written = mutableListOf<Library>()

        override fun library() = library

        override fun preferences() = preferences

        /** A write landing on the disk behind the editor, as an adopt's does before its post. */
        fun rewrite(change: (Library) -> Library) {
            library = change(library)
        }

        override fun writeLibrary(library: Library) {
            written += library
            this.library = library
        }
    }
}

private val pullUps = Exercise("pull-ups", "Pull-ups", ExerciseConfig.Reps(sets = 3, targetRepsMin = 8, restSec = 90.0))
private val benchPress =
    Exercise(
        "bench-press",
        "Bench Press",
        ExerciseConfig.Reps(sets = 5, targetRepsMin = 5, targetWeightKg = 100.0, restSec = 120.0),
    )
private val imperial = Preferences(UnitSystem.IMPERIAL, ThemePreference.SYSTEM, false, true, null)

private fun pushDay(block: WorkoutBlock) = Workout("push-day", "Push day", listOf(block))

private fun hasStateDescription(text: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, text)
