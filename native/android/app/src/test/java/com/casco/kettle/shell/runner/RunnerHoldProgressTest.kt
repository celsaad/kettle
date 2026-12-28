package com.casco.kettle.shell.runner

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.casco.kettle.domain.Exercise
import com.casco.kettle.domain.ExerciseConfig
import com.casco.kettle.domain.RunnerCommand
import com.casco.kettle.domain.RunnerPlan
import com.casco.kettle.domain.Session
import com.casco.kettle.domain.SessionEntry
import com.casco.kettle.domain.TimedHoldSetLog
import com.casco.kettle.domain.Workout
import com.casco.kettle.domain.buildSteps
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The ready-to-progress cue on a hold (#732): every planned hold at the top last session offers the
 * ladder's next (#715), or Swap, as the bodyweight reps set does ([RunnerRepAimTest]). In `pt`, so a
 * hardcoded English cue would fail.
 */
@RunWith(RobolectricTestRunner::class)
// A phone's size, as RunnerScreenTest's: the runner's screens don't scroll.
@Config(qualifiers = "pt-w411dp-h891dp")
class RunnerHoldProgressTest : RunnerScreenHarness() {
    /** Last session's [exerciseId]: one set at each of [holds] seconds. */
    private fun last(
        exerciseId: String,
        vararg holds: Double,
    ) = Session(
        1,
        "old",
        "w",
        null,
        null,
        null,
        "2026-08-01T10:00:00.000Z",
        "2026-08-01T10:30:00.000Z",
        listOf(SessionEntry.TimedHold(exerciseId, holds.map { TimedHoldSetLog(it, restTakenSec = 30.0) })),
    )

    @Test
    fun `a range held to its top on every set offers to progress, which opens Swap`() {
        prior = listOf(last("plank", 30.0, 30.0))
        show(running(plan(block(plank))))
        button("Pronto para evoluir")
            .assertIsTarget()
            .assert(
                SemanticsMatcher("opens Swap") {
                    it.config[SemanticsActions.OnClick].label == "Escolher um exercício mais difícil"
                },
            ).performClick()
        compose.onNodeWithText("Trocar Prancha").assertExists()
    }

    @Test
    fun `a fixed target held on every set is its top`() {
        prior = listOf(last("fixedhold", 30.0))
        show(running(plan(block(fixedHold))))
        button("Pronto para evoluir").assertExists()
    }

    @Test
    fun `a hold dropped short of the top, or one with no target, has no cue`() {
        prior = listOf(last("plank", 30.0, 22.0))
        show(running(plan(block(plank))))
        compose.onNodeWithText("Pronto para evoluir").assertDoesNotExist()
        prior = listOf(last("maxhold", 90.0))
        show(running(plan(block(maxHold))))
        compose.onNodeWithText("Pronto para evoluir").assertDoesNotExist()
    }

    @Test
    fun `with a next in its ladder, the cue names it and swaps it in for the session`() {
        val sidePlank = Exercise("side-plank", "Prancha lateral", ExerciseConfig.TimedHold(2, 20.0, 30.0, 30.0))
        val library = exercises.map { if (it.id == plank.id) plank.copy(next = sidePlank.id) else it } + sidePlank
        val workout = Workout("w", "Pernas", listOf(block(plank)))
        prior = listOf(last("plank", 30.0, 30.0))
        show(running(RunnerPlan.Runnable(workout, library, buildSteps(workout, library))))
        compose.onNodeWithText("Pronto para evoluir").assertDoesNotExist()
        button("Próximo: Prancha lateral")
            .assertIsTarget()
            .assert(
                SemanticsMatcher("swaps it in") {
                    it.config[SemanticsActions.OnClick].label == "Trocar por ele nesta sessão"
                },
            ).performClick()
        assertEquals(RunnerCommand.Swap(sidePlank, started(plan(block(plank))).snapshot.visit), sent.single())
    }

    @Test
    fun `no cue where Swap isn't offered, a library with nothing to swap to`() {
        val workout = Workout("w", "Pernas", listOf(block(plank)))
        val alone = RunnerPlan.Runnable(workout, listOf(plank), buildSteps(workout, listOf(plank)))
        prior = listOf(last("plank", 30.0, 30.0))
        show(running(alone))
        compose.onNodeWithText("Pronto para evoluir").assertDoesNotExist()
    }
}
