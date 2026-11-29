package com.casco.kettle.shell.exerciseeditor

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.CircuitMember
import com.casco.kettle.domain.Exercise
import com.casco.kettle.domain.ExerciseConfig
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.Preferences
import com.casco.kettle.domain.RepsSetLog
import com.casco.kettle.domain.Session
import com.casco.kettle.domain.SessionEntry
import com.casco.kettle.domain.SessionLog
import com.casco.kettle.domain.ThemePreference
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.domain.Workout
import com.casco.kettle.domain.WorkoutBlock
import com.casco.kettle.shell.files.FakeStoredFiles
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.files.adoptTargetWeight
import com.casco.kettle.shell.nav.Destination
import com.casco.kettle.shell.nav.Route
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
import java.io.IOException

/**
 * The exercise editor (#241), on the harness
 * recipe (#193): in `pt`, since an English assertion passes a hardcoded English string, with the files
 * faked behind [StoredFiles]. Each asserts on the library written, which is what Save writes.
 * Also: a write the disk refuses, a rename keeping its id, and the a11y.
 *
 * The validation's own cases are `:shared`'s (`ExerciseFormTest`); these cover the wiring.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt")
class ExerciseEditorScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var closed = 0

    private val opened = mutableListOf<Route>()

    private lateinit var latest: LatestFiles

    private fun show(
        id: String?,
        files: Files,
    ) {
        latest =
            LatestFiles(files, CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined).apply { reread() }
        compose.setContent {
            KettleTheme(darkTheme = false) {
                ExerciseEditorScreen(
                    id,
                    latest,
                    ExerciseEditorActions(close = { closed += 1 }, open = { opened += it }),
                )
            }
        }
    }

    /** A field, by the name it announces: its label, with its unit where it has one. */
    private fun type(
        name: String,
        text: String,
    ) = compose.onNode(hasContentDescription(name)).performScrollTo().performTextReplacement(text)

    /** A button by its words or name, scrolled to first where it scrolls: Save is pinned above the list (#441). */
    private fun press(label: String) =
        compose
            .onNode((hasText(label) or hasContentDescription(label)) and isButton)
            .apply { if (label != "Salvar") performScrollTo() }
            .performClick()

    /** A control inside the dialog, by its words or its name: the time picker's steppers. */
    private fun pressInDialog(label: String) =
        compose.onNode((hasText(label) or hasContentDescription(label)) and hasAnyAncestor(isDialog())).performClick()

    /** A button inside the dialog, never a same-named one on the screen under it. */
    private fun ComposeContentTestRule.pressDialogButton(label: String) =
        onNode(hasText(label) and hasAnyAncestor(isDialog())).performClick()

    private val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

    @Test
    fun `refuses a blank name`() {
        val files = Files()
        show(null, files)

        press("Salvar")

        compose.onNodeWithText("O nome é obrigatório.").assertExists()
        assertEquals(emptyList<Library>(), files.written)
    }

    // A typed field can still hold what the schema refuses: a cardio's duration needs a second at least.
    @Test
    fun `surfaces a config error and writes nothing`() {
        val files = Files()
        show(null, files)

        type("Nome", "Run")
        press("Cardio")
        type("Duração (seg)", "0")
        press("Salvar")

        compose.onNodeWithText("Duração precisa ser pelo menos 1.").assertExists()
        assertEquals(emptyList<Library>(), files.written)
        assertEquals(0, closed)
    }

    // Focusing + said "Aumentar Séries" and no number: the live region only speaks once the value moves.
    @Test
    fun `gives each stepper button the value it moves`() {
        show(null, Files())

        compose
            .onNodeWithContentDescription("Aumentar Séries")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "3"))
    }

    @Test
    fun `stores the config as numbers, not the strings the form holds`() {
        val files = Files()
        show(null, files)

        type("Nome", "Pull-ups")
        // From the new exercise's 3 × 8–12, 1:30: one set more, a minute's rest less.
        press("Aumentar Séries")
        repeat(2) { press("Diminuir Reps alvo") }
        press("Descanso, 1 minuto 30 segundos. Alterar")
        pressInDialog("Diminuir Minutos")
        compose.pressDialogButton("Concluir")
        press("Salvar")

        assertEquals(
            listOf(
                Exercise(
                    "pull-ups",
                    "Pull-ups",
                    ExerciseConfig.Reps(sets = 4, targetRepsMin = 6, targetRepsMax = 12, restSec = 30.0),
                ),
            ),
            files.written.single().exercises,
        )
        assertEquals(1, closed)
    }

    // A 50-rep or 100-round count is dozens of presses (#463): a tap on the value types it, as the session
    // editor's cells do.
    @Test
    fun `types a count by tapping its value, and saves it`() {
        val files = Files()
        show(null, files)

        type("Nome", "Pull-ups")
        press("Séries, 3")
        type("Séries", "50")
        press("Salvar")

        assertEquals(
            50L,
            (
                files.written
                    .single()
                    .exercises
                    .single()
                    .config as ExerciseConfig.Reps
            ).sets,
        )
    }

    // A typed count goes through validateConfig's ceilings, as every typed field does.
    @Test
    fun `refuses a typed count past its ceiling, and writes nothing`() {
        val files = Files()
        show(null, files)

        type("Nome", "Pull-ups")
        press("Séries, 3")
        type("Séries", "501")
        press("Salvar")

        compose.onNodeWithText("Séries pode ser no máximo 500.").assertExists()
        assertEquals(emptyList<Library>(), files.written)
        assertEquals(0, closed)
    }

    // A min typed past the max carries it up, as the stepper does, rather than a range Save refuses.
    @Test
    fun `carries the reps max up with a min typed past it`() {
        val files = Files()
        show(null, files)

        type("Nome", "Pull-ups")
        press("Reps alvo, 8")
        type("Reps alvo", "20")
        press("Salvar")

        val config =
            files.written
                .single()
                .exercises
                .single()
                .config as ExerciseConfig.Reps
        assertEquals(20L, config.targetRepsMin)
        assertEquals(null, config.targetRepsMax)
    }

    // Cleared and left, a count stays what it was: it fell back to the field's least, Sets 3 to 1.
    @Test
    fun `leaves a count cleared and closed as it was`() {
        val files = Files()
        show(null, files)

        type("Nome", "Pull-ups")
        press("Séries, 3")
        type("Séries", "")
        type("Nome", "Pull-ups")
        press("Salvar")

        assertEquals(
            3L,
            (
                files.written
                    .single()
                    .exercises
                    .single()
                    .config as ExerciseConfig.Reps
            ).sets,
        )
    }

    // The open field's close wrote the reps draft back over the hold just picked.
    @Test
    fun `switches type with a count open, and saves the new type`() {
        val files = Files()
        show(null, files)

        type("Nome", "Plank")
        press("Reps alvo, 8")
        type("Reps alvo", "")
        press("Isometria")
        press("Salvar")

        assertEquals(
            true,
            files.written
                .single()
                .exercises
                .single()
                .config is ExerciseConfig.TimedHold,
        )
    }

    // Each keystroke carried the max from the one before: "155" on its way to "15" left a max of 155.
    @Test
    fun `carries the reps max from what it was, not from the keystroke before`() {
        val files = Files()
        show(null, files)

        type("Nome", "Pull-ups")
        press("Reps alvo, 8")
        type("Reps alvo", "155")
        type("Reps alvo", "15")
        press("Salvar")

        val config =
            files.written
                .single()
                .exercises
                .single()
                .config as ExerciseConfig.Reps
        assertEquals(15L, config.targetRepsMin)
        assertEquals(null, config.targetRepsMax)
    }

    // A step pressed with a count open closes it first: the next keystroke undid the step, or the field
    // showed a number Save wouldn't write.
    @Test
    fun `a step pressed with a count open closes it, and the step stands`() {
        val files = Files()
        show(null, files)

        type("Nome", "Pull-ups")
        press("Reps alvo, 8")
        press("Aumentar Reps alvo (máx)")
        compose.onNode(hasContentDescription("Reps alvo") and hasSetTextAction()).assertDoesNotExist()
        press("Salvar")

        val config =
            files.written
                .single()
                .exercises
                .single()
                .config as ExerciseConfig.Reps
        assertEquals(8L, config.targetRepsMin)
        assertEquals(13L, config.targetRepsMax)
    }

    // A max typed below the min is held at it, as the steppers keep them: both had gone disabled.
    @Test
    fun `holds a reps max typed below the min at the min`() {
        show(null, Files())

        press("Reps alvo (máx), 12")
        type("Reps alvo (máx)", "5")

        compose.onNodeWithContentDescription("Aumentar Reps alvo (máx)").assertIsEnabled()
    }

    // Each type keys a different config: switching an existing one's would zero every field.
    @Test
    fun `locks the type of an exercise that already exists`() {
        val files = Files(exercises = listOf(pullUps))
        show("pull-ups", files)

        // Only its own type shows, locked and saying why: no pill to pick another.
        compose.onNode(hasText("HIIT") and isButton).assertDoesNotExist()
        compose.onNode(hasText("Reps") and isButton).assertIsNotEnabled()
        compose.onNode(hasText("Reps") and isButton).assert(hasStateDescription("Definido na criação"))
        press("Salvar")

        assertEquals(
            pullUps,
            files.written
                .single()
                .exercises
                .single(),
        )
    }

    // A reps "Plank" replaced the seeded timed one, and every workout using it moved with it (#609).
    @Test
    fun `refuses a name another exercise has, and opens that one instead`() {
        val plank = Exercise("plank", "Plank", ExerciseConfig.TimedHold(sets = 3, restSec = 60.0))
        val files = Files(exercises = listOf(plank))
        show(null, files)

        type("Nome", "plank!")
        press("Salvar")

        compose.onNodeWithText("Você já tem um exercício chamado Plank.").assertExists()
        assertEquals(emptyList<Library>(), files.written)
        // Pinned with Save, above what scrolls.
        compose.onNode(hasText("Abrir") and isButton).assertHeightIsAtLeast(44.dp).performClick()
        assertEquals(listOf(Route(Destination.ExerciseDetail, mapOf("id" to "plank"))), opened)
        assertEquals(0, closed)
    }

    @Test
    fun `keeps the id through a rename, so no workout loses it`() {
        val files =
            Files(exercises = listOf(pullUps), workouts = listOf(pushDay(WorkoutBlock.ExerciseBlock("pull-ups"))))
        show("pull-ups", files)

        type("Nome", "Chin-ups")
        press("Salvar")

        assertEquals(listOf(pullUps.copy(name = "Chin-ups")), files.written.single().exercises)
    }

    // weight units

    @Test
    fun `labels the weight field and fills it in the chosen unit`() {
        show("bench-press", Files(exercises = listOf(benchPress), preferences = imperial))

        // "Peso", not "Weight": the label is translated around the unit.
        compose.onNodeWithText("Peso (lb) · opcional").assertExists()
        compose.onNodeWithContentDescription("Peso (lb)").assert(hasText("220.5"))
    }

    @Test
    fun `stores a weight typed in pounds as kilograms`() {
        val files = Files(exercises = listOf(benchPress), preferences = imperial)
        show("bench-press", files)

        type("Peso (lb)", "225")
        press("Salvar")

        assertEquals(
            102.06,
            (
                files.written
                    .single()
                    .exercises
                    .single()
                    .config as ExerciseConfig.Reps
            ).targetWeightKg,
        )
    }

    /** 100 kg shows as 220.5 lb, which converts back to 100.02: an unrelated edit must not move it. */
    @Test
    fun `leaves an untouched weight exactly as stored when saving an unrelated change`() {
        val files = Files(exercises = listOf(benchPress), preferences = imperial)
        show("bench-press", files)

        press("Aumentar Séries")
        press("Salvar")

        val config =
            files.written
                .single()
                .exercises
                .single()
                .config as ExerciseConfig.Reps
        assertEquals(6L, config.sets)
        assertEquals(100.0, config.targetWeightKg)
    }

    // Weights are stored in kilograms always, and the form says what the file keeps.
    @Test
    fun `says in pounds what the file keeps in kilograms`() {
        show("bench-press", Files(exercises = listOf(benchPress), preferences = imperial))

        compose.onNodeWithText("Seu arquivo guarda como 100 kg.").performScrollTo().assertExists()
    }

    @Test
    fun `says nothing of kilograms to a reader in kilograms`() {
        show("bench-press", Files(exercises = listOf(benchPress)))

        compose.onNodeWithText("Seu arquivo guarda como", substring = true).assertDoesNotExist()
    }

    // reps as a range

    @Test
    fun `steps the reps into a range, says what it reads as, and saves it`() {
        val files = Files(exercises = listOf(pullUps))
        show("pull-ups", files)
        compose.onNodeWithText("Fica 3 × 8. O mesmo número duas vezes salva uma contagem fixa, 3 × 8.").assertExists()

        repeat(4) { press("Aumentar Reps alvo (máx)") }

        compose
            .onNodeWithText(
                "Fica 3 × 8–12. O mesmo número duas vezes salva uma contagem fixa, 3 × 8.",
            ).assertExists()
        press("Salvar")
        assertEquals(
            12L,
            (
                files.written
                    .single()
                    .exercises
                    .single()
                    .config as ExerciseConfig.Reps
            ).targetRepsMax,
        )
    }

    // A new exercise starts at a plausible target (#456), and Save takes what its controls show.
    @Test
    fun `saves a new exercise as its controls show it`() {
        val files = Files()
        show(null, files)

        type("Nome", "Pull-ups")
        press("Salvar")

        assertEquals(
            ExerciseConfig.Reps(sets = 3, targetRepsMin = 8, targetRepsMax = 12, restSec = 90.0),
            files.written
                .single()
                .exercises
                .single()
                .config,
        )
    }

    // Its own starting target, not the reps one: 0:30 on and off for 8 rounds.
    @Test
    fun `saves a new HIIT as its controls show it`() {
        val files = Files()
        show(null, files)

        type("Nome", "Sprints")
        press("HIIT")
        press("Salvar")

        assertEquals(
            ExerciseConfig.Hiit(workSec = 30.0, restSec = 30.0, rounds = 8),
            files.written
                .single()
                .exercises
                .single()
                .config,
        )
    }

    @Test
    fun `groups the config under target, load and timing`() {
        show("bench-press", Files(exercises = listOf(benchPress)))

        for (heading in listOf(
            "Alvo",
            "Carga",
            "Tempo",
        )) {
            compose.onNode(hasText(heading) and isHeading()).assertExists()
        }
    }

    // deleting

    @Test
    fun `refuses to delete an exercise a workout uses as a plain block`() {
        val files =
            Files(exercises = listOf(pullUps), workouts = listOf(pushDay(WorkoutBlock.ExerciseBlock("pull-ups"))))
        show("pull-ups", files)

        val delete = compose.onNode(hasText("Excluir exercício") and isButton)
        delete.assertIsNotEnabled()
        // Why, on the button itself, so TalkBack says it with the button.
        delete.assert(
            hasStateDescription("Não dá para excluir enquanto for usado por Push day. Tire-o de lá primeiro."),
        )
        assertEquals(emptyList<Library>(), files.written)
    }

    // The branch a click-through misses: a circuit member is a second, differently shaped reference.
    @Test
    fun `also refuses when the only use is inside a circuit`() {
        val circuit =
            WorkoutBlock.Circuit(
                rounds = 3,
                members = listOf(CircuitMember("pull-ups"), CircuitMember("dips")),
            )
        val files = Files(exercises = listOf(pullUps), workouts = listOf(pushDay(circuit)))
        show("pull-ups", files)

        compose.onNode(hasText("Excluir exercício") and isButton).assertIsNotEnabled()
        assertEquals(emptyList<Library>(), files.written)
    }

    @Test
    fun `deletes an unreferenced exercise once confirmed`() {
        val files = Files(exercises = listOf(pullUps))
        show("pull-ups", files)

        press("Excluir exercício")
        compose.onNodeWithText("Excluir exercício?").assertExists()
        compose.pressDialogButton("Excluir")

        assertEquals(emptyList<Exercise>(), files.written.single().exercises)
        assertEquals(1, closed)
    }

    @Test
    fun `deletes nothing when the confirm is cancelled`() {
        val files = Files(exercises = listOf(pullUps))
        show("pull-ups", files)

        press("Excluir exercício")
        compose.pressDialogButton("Cancelar")

        assertEquals(emptyList<Library>(), files.written)
        assertEquals(0, closed)
    }

    /**
     * The library can change while the sheet is up: a read on the return to the app, or an adopt. A
     * workout that starts using the exercise while the confirm is open must stop the delete there,
     * or the workout is left pointing at nothing.
     */
    @Test
    fun `checks again at the confirm, against the library as it is by then`() {
        val files = Files(exercises = listOf(pullUps))
        show("pull-ups", files)

        press("Excluir exercício")
        files.rewrite { it.copy(workouts = listOf(pushDay(WorkoutBlock.ExerciseBlock("pull-ups")))) }
        latest.reread()
        compose.pressDialogButton("Excluir")

        compose
            .onNode(
                hasText("Excluir exercício") and isButton,
            ).assert(hasStateDescription("Não dá para excluir enquanto for usado por Push day. Tire-o de lá primeiro."))
        assertEquals(emptyList<Library>(), files.written)
        assertEquals(0, closed)
    }

    /**
     * The same, with the workout landing on the disk but not yet shown, as an adopt does before its post
     * (#610): the check under the library's lock still sees it, and nothing is written.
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

    /**
     * Deleted elsewhere while the sheet was up: Save puts it back, with the edit. What was typed is
     * the newer intent, and nothing can point at it, since its delete needed no workout to use it.
     */
    @Test
    fun `puts back an exercise deleted underneath it, with the edit`() {
        val files = Files(exercises = listOf(pullUps))
        show("pull-ups", files)

        press("Aumentar Séries")
        files.rewrite { it.copy(exercises = emptyList()) }
        latest.reread()
        press("Salvar")

        assertEquals(
            listOf(pullUps.copy(config = (pullUps.config as ExerciseConfig.Reps).copy(sets = 4))),
            files.written.single().exercises,
        )
    }

    // the bundled drawing

    @Test
    fun `shows the art for a seeded exercise, described in the active language`() {
        show("plank", Files(exercises = listOf(plank)))

        compose
            .onNodeWithContentDescription("Prancha: antebraços no chão, corpo mantido em linha reta.")
            .performScrollTo()
            .assertExists()
    }

    // Most of a real library: an empty frame on every one of them would be worse than the silence.
    @Test
    fun `shows nothing for an exercise the user wrote themselves`() {
        show("pull-ups", Files(exercises = listOf(pullUps)))

        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Image)).assertDoesNotExist()
    }

    // The sheet is still dismissing after its write lands: a second Save wrote again, and its close
    // popped the screen under the sheet (#277).
    @Test
    fun `writes and closes once for a Save tapped after the first has landed`() {
        val files = Files(exercises = listOf(pullUps))
        show("pull-ups", files)

        press("Salvar")
        press("Salvar")

        assertEquals(1, files.written.size)
        assertEquals(1, closed)
    }

    // Tapped while the sheet was still dismissing after the delete, Save wrote the exercise back (#277).
    @Test
    fun `keeps a deleted exercise deleted through a Save tapped after the delete has landed`() {
        val files = Files(exercises = listOf(pullUps))
        show("pull-ups", files)

        press("Excluir exercício")
        compose.pressDialogButton("Excluir")
        press("Salvar")

        assertEquals(listOf(emptyList<Exercise>()), files.written.map { it.exercises })
        assertEquals(1, closed)
    }

    // A refused write leaves the sheet up, so a retry must still be able to write and close it.
    @Test
    fun `writes and closes on a retried Save once the disk takes it`() {
        val files = Files(exercises = listOf(pullUps)).apply { failure = IOException("disk full") }
        show("pull-ups", files)

        press("Salvar")
        files.failure = null
        press("Salvar")

        assertEquals(1, files.written.size)
        assertEquals(1, closed)
    }

    // Degrading beats losing the edit: the sheet stays open, with it, and says why.
    @Test
    fun `stays open and says why when the disk refuses the write`() {
        val files = Files(exercises = listOf(pullUps)).apply { failure = IOException("disk full") }
        show("pull-ups", files)

        press("Salvar")

        compose.onNodeWithText("Não foi possível salvar: disk full").assertExists()
        assertEquals(0, closed)
    }

    /** Recent moved to Exercise detail (#413), which the editor's form is now one tap behind. */
    @Test
    fun `leaves the exercise's history to its detail`() {
        val logged = session("done", "2026-07-24T10:00:00.000Z")
        show("pull-ups", Files(exercises = listOf(pullUps), sessions = listOf(logged)))

        compose.onNodeWithText("Recente").assertDoesNotExist()
        compose.onNodeWithText("24 de jul.").assertDoesNotExist()
    }

    @Test
    fun `titles a new exercise and an edited one apart`() {
        show(null, Files())

        compose.onNode(hasText("Novo exercício") and isHeading()).assertExists()
        compose.onNodeWithText("Excluir exercício").assertDoesNotExist()
    }

    // ja: the language whose brackets, separator and order all differ from English's (#272)

    @Test
    @Config(qualifiers = "ja")
    fun `brackets a unit and marks an optional field the way Japanese does`() {
        show("plank", Files(exercises = listOf(plank)))

        compose.onNodeWithText("ホールド（秒）（任意）").performScrollTo().assertExists()
        // The rest is a time button now, named in Japanese's own order and words.
        compose.onNodeWithContentDescription("休憩、1分。変更").performScrollTo().assertExists()
    }

    @Test
    @Config(qualifiers = "ja")
    fun `lists the workouts using it with the Japanese separator`() {
        val legDay = Workout("leg-day", "Leg day", listOf(WorkoutBlock.ExerciseBlock("pull-ups")))
        val files =
            Files(
                exercises = listOf(pullUps),
                workouts = listOf(pushDay(WorkoutBlock.ExerciseBlock("pull-ups")), legDay),
            )
        show("pull-ups", files)

        compose
            .onNode(hasText("エクササイズを削除") and isButton)
            .assert(hasStateDescription("Push day、Leg dayで使用中のため削除できません。先にそこから外してください。"))
    }

    // a11y

    @Test
    fun `every control is a button at least 44dp tall`() {
        show("pull-ups", Files(exercises = listOf(pullUps)))

        for (label in listOf(
            "Reps",
            "Salvar",
            "Excluir exercício",
            "Aumentar Séries",
            "Séries, 3",
            "Descanso, 1 minuto 30 segundos. Alterar",
        )) {
            compose
                .onNode((hasText(label) or hasContentDescription(label)) and isButton)
                .apply { if (label != "Salvar") performScrollTo() }
                .assertHeightIsAtLeast(44.dp)
        }
    }

    private class Files(
        exercises: List<Exercise> = emptyList(),
        private val workouts: List<Workout> = emptyList(),
        private val preferences: Preferences? = null,
        private val sessions: List<Session> = emptyList(),
    ) : FakeStoredFiles() {
        private var library = Library(1, exercises, workouts, emptyList())
        val written = mutableListOf<Library>()

        /** Thrown by the next write, as a full disk would. */
        var failure: IOException? = null

        override fun sessionLog() = SessionLog(sessions, emptyList())

        override fun library() = library

        override fun preferences() = preferences

        /** RN writing the library behind the editor's back, as `.dev`'s second writer can. */
        fun rewrite(change: (Library) -> Library) {
            library = change(library)
        }

        override fun writeLibrary(library: Library) {
            failure?.let { throw it }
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
private val plank = Exercise("plank", "Prancha", ExerciseConfig.TimedHold(sets = 3, holdSecMin = 30.0, restSec = 60.0))
private val imperial = Preferences(UnitSystem.IMPERIAL, ThemePreference.SYSTEM, false, true, null)

private fun pushDay(block: WorkoutBlock) = Workout("push-day", "Push day", listOf(block))

private fun session(
    id: String,
    endedAt: String?,
) = Session(
    1,
    id,
    null,
    null,
    null,
    null,
    "2026-07-24T09:00:00.000Z",
    endedAt,
    listOf(SessionEntry.Reps("pull-ups", listOf(RepsSetLog(reps = 8, restTakenSec = 90.0)))),
)

private fun hasStateDescription(text: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, text)
