package com.casco.kettle.shell.runner

import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.casco.kettle.domain.Exercise
import com.casco.kettle.domain.ExerciseConfig
import com.casco.kettle.domain.LoadedDistanceSetLog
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
 * A loaded-distance set's screen (#675): the set line with its distance, the count-up clock, the load and
 * Done, last time's best set, and the rest screen's "Next set's load". In `pt`, so a hardcoded English word
 * can't pass.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-w411dp-h891dp")
class RunnerLoadedDistanceScreenTest : RunnerScreenHarness() {
    private val sled =
        Exercise("sled", "Trenó", ExerciseConfig.LoadedDistance(50.0, sets = 3, restSec = 90.0, targetWeightKg = 140.0))

    private fun planOf(exercise: Exercise): RunnerPlan.Runnable {
        val workout = Workout("w", "Pernas", listOf(block(exercise)))
        val all = exercises + sled
        return RunnerPlan.Runnable(workout, all, buildSteps(workout, all))
    }

    private fun finished(entry: SessionEntry) =
        Session(1, "old", "w", null, null, null, "2026-08-01T10:00:00.000Z", "2026-08-01T10:30:00.000Z", listOf(entry))

    @Test
    fun `shows the set with its distance, the load, and Done`() {
        show(running(planOf(sled)))
        compose.onNodeWithText("Com carga · série 1 de 3 · 50 m").assertExists()
        compose.onNodeWithText("Carga").assertExists()
        button("Concluir").assertIsTarget().performClick()
        assertEquals(RunnerCommand.Advance(FIRST_VISIT), sent.last())
    }

    @Test
    fun `last time is the best set, with its distance when it differs`() {
        prior =
            listOf(finished(SessionEntry.LoadedDistance(sled.id, 40.0, listOf(LoadedDistanceSetLog(41.0, 152.0, 0.0)))))
        show(running(planOf(sled)))
        compose.onNodeWithText("Da última vez · 152 kg · 0:41 · 40 m").assertExists()
    }

    @Test
    fun `the rest between sets sets the next set's load`() {
        val plan = planOf(sled)
        show(running(plan, started(plan).advanced()))
        compose.onNodeWithText("Carga da próxima série").assertExists()
        compose.onNodeWithContentDescription("Carga da próxima série", substring = true).assertExists()
    }
}
