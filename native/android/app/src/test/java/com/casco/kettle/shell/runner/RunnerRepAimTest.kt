package com.casco.kettle.shell.runner

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.casco.kettle.domain.Exercise
import com.casco.kettle.domain.ExerciseConfig
import com.casco.kettle.domain.RepsSetLog
import com.casco.kettle.domain.RunnerCommand
import com.casco.kettle.domain.RunnerPlan
import com.casco.kettle.domain.Session
import com.casco.kettle.domain.SessionEntry
import com.casco.kettle.domain.Workout
import com.casco.kettle.domain.buildSteps
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The rep half of double progression on the reps set (#714): the aim in the target line on the weakest
 * set, and the bodyweight cue in Try's place, which opens Swap, or swaps in the ladder's next (#715).
 * In `pt`, as [RunnerScreenTest] is.
 */
@RunWith(RobolectricTestRunner::class)
// A phone's size, as RunnerScreenTest's: the runner's screens don't scroll.
@Config(qualifiers = "pt-w411dp-h891dp")
class RunnerRepAimTest : RunnerScreenHarness() {
    /** Last session's [exerciseId]: one set at each of [reps], at [kg] (null for bodyweight). */
    private fun last(
        exerciseId: String,
        vararg reps: Long,
        kg: Double? = null,
    ) = Session(
        1,
        "old",
        "w",
        null,
        null,
        null,
        "2026-08-01T10:00:00.000Z",
        "2026-08-01T10:30:00.000Z",
        listOf(SessionEntry.Reps(exerciseId, reps.map { RepsSetLog(it, kg, restTakenSec = 90.0) })),
    )

    @Test
    fun `the weakest set's target line carries the aim, and its counter opens on last time`() {
        prior = listOf(last("dips", 8, 6))
        show(running(plan(block(dips))))
        compose.onNodeWithText("Reps feitas · meta 5–8").assertExists()
        // Set 2, past set 1's log and the rest after it.
        show(running(plan(block(dips)), started(plan(block(dips))).advanced().advanced()))
        compose.onNodeWithText("Reps feitas · busque 7 · meta 5–8").assertExists()
        compose.onNodeWithText("6").assertExists()
    }

    @Test
    fun `a bodyweight exercise at the top offers to progress, which opens Swap`() {
        prior = listOf(last("dips", 8, 8))
        show(running(plan(block(dips))))
        button("Pronto para evoluir")
            .assertIsTarget()
            .assert(
                SemanticsMatcher("opens Swap") {
                    it.config[SemanticsActions.OnClick].label ==
                        "Escolher um exercício mais difícil"
                },
            ).performClick()
        compose.onNodeWithText("Trocar Paralelas").assertExists()
    }

    @Test
    fun `with a next in its ladder, the cue names it and swaps it in for the session`() {
        // #715: the harder variation is named by the user's own words, and a tap sends the swap itself.
        val ringDips = Exercise("ring-dips", "Paralelas nas argolas", ExerciseConfig.Reps(2, 5, 8, null, 90.0))
        val laddered = dips.copy(next = ringDips.id)
        val library = exercises.map { if (it.id == dips.id) laddered else it } + ringDips
        val workout = Workout("w", "Pernas", listOf(block(dips)))
        prior = listOf(last("dips", 8, 8))
        show(running(RunnerPlan.Runnable(workout, library, buildSteps(workout, library))))
        compose.onNodeWithText("Pronto para evoluir").assertDoesNotExist()
        button("Próximo: Paralelas nas argolas")
            .assertIsTarget()
            .assert(
                SemanticsMatcher("swaps it in") {
                    it.config[SemanticsActions.OnClick].label == "Trocar por ele nesta sessão"
                },
            ).performClick()
        assertEquals(RunnerCommand.Swap(ringDips, started(plan(block(dips))).snapshot.visit), sent.single())
    }

    @Test
    fun `a next of another type reads as none, and the cue opens Swap`() {
        val library = exercises.map { if (it.id == dips.id) dips.copy(next = plank.id) else it }
        val workout = Workout("w", "Pernas", listOf(block(dips)))
        prior = listOf(last("dips", 8, 8))
        show(running(RunnerPlan.Runnable(workout, library, buildSteps(workout, library))))
        button("Pronto para evoluir").assertExists()
    }

    @Test
    fun `a weighted exercise at the top gets Try, not the cue`() {
        prior = listOf(last("bench", 12, 12, kg = 60.0))
        show(running(plan(block(bench))))
        button("Tentar 62.5 kg").assertExists()
        compose.onNodeWithText("Pronto para evoluir").assertDoesNotExist()
    }

    @Test
    fun `no cue where Swap isn't offered, a library with nothing to swap to`() {
        // Dips alone: swapChoices has no other exercise, so the cue would open an empty sheet.
        val workout = Workout("w", "Pernas", listOf(block(dips)))
        val alone = RunnerPlan.Runnable(workout, listOf(dips), buildSteps(workout, listOf(dips)))
        prior = listOf(last("dips", 8, 8))
        show(running(alone))
        compose.onNodeWithText("Da última vez · 8 repetições").assertExists()
        compose.onNodeWithText("Pronto para evoluir").assertDoesNotExist()
    }
}
