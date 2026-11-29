package com.casco.kettle.shell.workouteditor

import androidx.compose.ui.test.performTextReplacement
import com.casco.kettle.domain.Workout
import kotlinx.coroutines.asCoroutineDispatcher
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The workout editor's wiring of the write gate (#612): what its quick-add's write, which doesn't close
 * the sheet, does to a Save, a Delete or a second create tapped while it is landing. Split out of
 * `WorkoutEditorScreenTest` when it outgrew detekt's class size; the gate itself is `EditorWritesTest`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-w400dp-h4000dp")
class WorkoutEditorWritesTest : WorkoutEditorHarness() {
    /**
     * The read after the quick-add's write is launched, not awaited. A Save in between built on the
     * library from before it, and wrote a workout pointing at an exercise the file no longer held.
     */
    @Test
    fun `saves a quick-added exercise with the workout, though the read after its write hasn't landed`() {
        val io = Steps()
        val files = Files()
        show(files = files, io = io.asCoroutineDispatcher())
        io.run()
        press("+ Adicionar exercício")
        createExercise("Ring Row")
        // The write lands; the read it launches doesn't, yet.
        io.runFirst()

        type("Nome", "Row day")
        press("Salvar")
        settle(io)

        val saved = files.written.last()
        assertEquals("ring-row", saved.exercises.last().id)
        assertEquals(listOf("ring-row"), saved.workouts.single().exerciseIds())
    }

    // A Save while the quick-add was still being written did nothing, and wanted a second tap.
    @Test
    fun `saves once the quick-add's write lands, when Save is tapped while it is landing`() {
        val io = Steps()
        val files = Files()
        show(files = files, io = io.asCoroutineDispatcher())
        io.run()
        type("Nome", "Row day")
        press("+ Adicionar exercício")
        createExercise("Ring Row")

        press("Salvar")
        settle(io)

        assertEquals(listOf("ring-row"), files.savedWorkout("row-day").exerciseIds())
        assertEquals(1, closed)
    }

    // A Save is the one write here whose `closes` is the editor's to pick: picked wrong, the second tap of
    // a double tap queued behind it, wrote again, and closed twice, popping the screen under the sheet.
    @Test
    fun `writes and closes once for a double-tapped Save`() {
        val io = Steps()
        val files = Files(workouts = listOf(pushDay()))
        // An edit, not a new workout: a second Save of a new one is refused for the name the first took,
        // which would pass this whatever `closes` said.
        show("push-day", files, io.asCoroutineDispatcher())
        io.run()

        press("Salvar")
        press("Salvar")
        settle(io)

        assertEquals(1, files.written.size)
        assertEquals(1, closed)
    }

    // Queued behind the first, a second create would write it again and, in a circuit being built, whose
    // picker stays up, untick it: it is dropped while the first is landing.
    @Test
    fun `ticks a quick-added circuit member once for a double-tapped create`() {
        val io = Steps()
        val files = Files()
        show(files = files, io = io.asCoroutineDispatcher())
        io.run()
        press("+ Adicionar circuito")
        press("Pull-ups")
        createExercise("Ring Row")
        press("Criar e adicionar")
        settle(io)

        assertEquals(1, files.written.size)
        named("Adicionar circuito (2)").assertExists()
    }

    // Through the queue, a second create took the one slot from the Save waiting behind the first, and
    // the Save was lost.
    @Test
    fun `keeps a Save queued behind the quick-add through a second tap of create`() {
        val io = Steps()
        val files = Files()
        show(files = files, io = io.asCoroutineDispatcher())
        io.run()
        type("Nome", "Row day")
        press("+ Adicionar exercício")
        createExercise("Ring Row")
        press("Salvar")
        press("Criar e adicionar")
        settle(io)

        assertEquals(listOf("ring-row"), files.savedWorkout("row-day").exerciseIds())
        assertEquals(1, closed)
    }

    // A Delete confirmed while the quick-add was still being written closed the confirm and did nothing
    // (#612), where a Save in the same window was queued.
    @Test
    fun `deletes once the quick-add's write lands, when Delete is confirmed while it is landing`() {
        val io = Steps()
        val files = Files(workouts = listOf(pushDay()))
        show("push-day", files, io.asCoroutineDispatcher())
        io.run()
        press("+ Adicionar exercício")
        createExercise("Ring Row")

        press("Excluir treino")
        compose.pressDialogButton("Excluir")
        settle(io)

        // The quick-add's write, then the delete's, which keeps the exercise it made.
        assertEquals(listOf(listOf("push-day"), emptyList()), files.written.map { w -> w.workouts.map { it.id } })
        assertEquals(
            "ring-row",
            files.written
                .last()
                .exercises
                .last()
                .id,
        )
        assertEquals(1, closed)
    }

    // Tapped while the sheet was still dismissing after the delete, Save wrote the workout back (#277).
    @Test
    fun `keeps a deleted workout deleted through a Save tapped after the delete has landed`() {
        val files = Files(workouts = listOf(pushDay()))
        show("push-day", files)

        press("Excluir treino")
        compose.pressDialogButton("Excluir")
        press("Salvar")

        assertEquals(listOf(emptyList<Workout>()), files.written.map { it.workouts })
        assertEquals(1, closed)
    }

    // A closed sheet has nothing further to write, a quick-added exercise included.
    @Test
    fun `writes no quick-added exercise once the sheet has closed`() {
        val files = Files(workouts = listOf(pushDay()))
        show("push-day", files)
        press("+ Adicionar exercício")
        press("+ Novo exercício")

        press("Salvar")
        quickAddName().performTextReplacement("Ring Row")
        type("Séries", "3")
        type("Reps alvo", "8")
        type("Descanso (seg)", "90")
        press("Criar e adicionar")

        assertEquals(1, files.written.size)
        assertEquals(1, closed)
    }
}
