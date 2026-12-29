package com.casco.kettle.shell.runner

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.casco.kettle.domain.Exercise
import com.casco.kettle.domain.ExerciseConfig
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
 * A for time's screen (#649): the race, the held finish's Done and Undo, the load and last time. In `pt`,
 * as [RunnerScreenTest] is, so a hardcoded English word can't pass.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-w411dp-h891dp")
class RunnerForTimeScreenTest : RunnerScreenHarness() {
    private val fran =
        Exercise("fran", "Fran", ExerciseConfig.ForTime(rounds = 3, timeCapSec = 600.0, targetWeightKg = 40.0))
    private val thrusters = Exercise("thrusters", "Thrusters", ExerciseConfig.Amrap(600.0, targetWeightKg = 30.0))

    private fun planOf(exercise: Exercise): RunnerPlan.Runnable {
        val workout = Workout("w", "Pernas", listOf(block(exercise)))
        val all = exercises + fran + thrusters
        return RunnerPlan.Runnable(workout, all, buildSteps(workout, all))
    }

    private fun finished(entry: SessionEntry) =
        Session(1, "old", "w", null, null, null, "2026-08-01T10:00:00.000Z", "2026-08-01T10:30:00.000Z", listOf(entry))

    @Test
    fun `races with rounds against the target, the load, and no Skip`() {
        show(running(planOf(fran)))
        compose.onNodeWithText("Por tempo · rodada 1 de 3").assertExists()
        compose.onNodeWithText("0 de 3 rodadas").assertExists()
        compose.onNodeWithText("Carga").assertExists()
        button("Pular").assertDoesNotExist()
        button("Rodada 1 feita").assertIsTarget().performClick()
        assertEquals(RunnerCommand.SetRounds(1, FIRST_VISIT), sent.last())
    }

    @Test
    fun `the held finish says the time is taken, and offers Done and Undo`() {
        val plan = planOf(fran)
        show(running(plan, started(plan).after(RunnerCommand.SetRounds(3, FIRST_VISIT))))
        compose.onNodeWithText("Por tempo · concluído").assertExists()
        compose
            .onNode(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.StateDescription,
                    "Tempo parado em 0:00, aguardando Concluir",
                ),
            ).assertExists()
        button("Rodada 4 feita").assertDoesNotExist()
        button("Desfazer").assertIsTarget().performClick()
        assertEquals(RunnerCommand.SetRounds(2, FIRST_VISIT), sent.last())
        button("Concluir").assertIsTarget().performClick()
        assertEquals(RunnerCommand.Advance(FIRST_VISIT), sent.last())
    }

    @Test
    fun `last time reads a capped run with its rounds and the unfinished marker`() {
        prior = listOf(finished(SessionEntry.ForTime(fran.id, false, 2, 600.0, extraReps = 14)))
        show(running(planOf(fran)))
        compose.onNodeWithText("0 de 3 rodadas · última vez 2 rodadas + 14 repetições · não concluído").assertExists()
    }

    @Test
    fun `a loaded AMRAP shows its load, and last time says the load it was done at`() {
        prior = listOf(finished(SessionEntry.Amrap(thrusters.id, 7, null, weightKg = 35.0)))
        show(running(planOf(thrusters)))
        compose.onNodeWithText("0 rodadas · última vez 7 · 35 kg").assertExists()
        compose.onNodeWithText("Carga").assertExists()
    }
}
