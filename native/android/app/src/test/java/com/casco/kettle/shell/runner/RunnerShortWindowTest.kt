package com.casco.kettle.shell.runner

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.casco.kettle.domain.Exercise
import com.casco.kettle.domain.ExerciseConfig
import com.casco.kettle.domain.RunnerPlan
import com.casco.kettle.domain.Workout
import com.casco.kettle.domain.WorkoutBlock
import com.casco.kettle.domain.buildSteps
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A step with under 480dp of room: a phone in split-screen, a short desktop window (#654). Pinning the
 * effort track with the bottom row left the reps step's top and middle a strip too thin to show the load
 * or the reps, with nothing to say they were there. Only the bottom row stays pinned now.
 */
@RunWith(RobolectricTestRunner::class)
// What a 411×438dp split-screen window leaves once the status and navigation bars take theirs, which
// Robolectric doesn't draw.
@Config(qualifiers = "pt-w411dp-h384dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RunnerShortWindowTest : RunnerScreenHarness() {
    /** The seed's push-ups, whose two-line note is what took the strip. */
    private val pushUps =
        Exercise(
            "push",
            "Flexão",
            ExerciseConfig.Reps(3, 8, 15, 60.0, 90.0),
            notes =
                "Pare duas reps antes da falha. Faça 15 em todas as séries duas vezes antes de passar a uma " +
                    "variação mais difícil.",
        )

    private fun pushPlan(): RunnerPlan.Runnable {
        val all = exercises + pushUps
        val workout = Workout("w", "Pernas", listOf(WorkoutBlock.ExerciseBlock(pushUps.id)))
        return RunnerPlan.Runnable(workout, all, buildSteps(workout, all))
    }

    @Test
    fun `the reps step shows its load with Log set still on screen`() {
        show(running(pushPlan()))
        button("Aumentar carga").assertIsDisplayed()
        button("Registrar série").assertIsDisplayed()
    }

    @Test
    fun `the effort track scrolls with the step, and only Log set stays pinned`() {
        show(running(pushPlan()))
        // Pinned, it was what took the room: below the fold now, under the reps.
        compose.onNodeWithText("Esforço · opcional").assertIsNotDisplayed()
        compose.onRoot().performTouchInput { swipeUp(startY = centerY, endY = top) }
        button("Aumentar Repetições").assertIsDisplayed()
        compose.onRoot().performTouchInput { swipeUp(startY = centerY, endY = top) }
        compose.onNodeWithText("Esforço · opcional").assertIsDisplayed()
        button("Registrar série").assertIsDisplayed()
    }

    /**
     * 320×480dp at 200% text, less the status and navigation bars (#721): Log set takes its own line over
     * Back, and the name, Sets and Swap and the note filled the scroll, the load's −/+ starting under the
     * bottom row. The load comes straight after the name in a short room, the note after it.
     */
    @Test
    @Config(qualifiers = "pt-w320dp-h440dp")
    fun `at 200 percent text on a small phone the load's minus and plus sit above Log set`() {
        fontScale = 2f
        show(running(pushPlan()))
        val logSet = button("Registrar série").assertIsDisplayed().getUnclippedBoundsInRoot()
        for (label in listOf("Diminuir carga", "Aumentar carga")) {
            val bounds = button(label).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue("$label ends at ${bounds.bottom}, Log set starts at ${logSet.top}", bounds.bottom <= logSet.top)
        }
        val note = compose.onNodeWithText("Pare duas", substring = true).getUnclippedBoundsInRoot()
        assertTrue(note.top >= button("Aumentar carga").getUnclippedBoundsInRoot().bottom)
    }

    /**
     * The ticket's short desktop window, ~1067×293dp in freeform on a tablet: less room than any phone
     * case, so even the load is a scroll away, but Log set stays on screen and the scroll gets there.
     */
    @Test
    @Config(qualifiers = "pt-w1067dp-h260dp")
    fun `a short desktop window keeps Log set, and the load is a scroll away`() {
        show(running(pushPlan()))
        button("Registrar série").assertIsDisplayed()
        // Scrolled to rather than swiped: the load sits right under the name in a short room (#721), so a
        // fixed swipe overshoots it.
        button("Aumentar carga").performScrollTo().assertIsDisplayed()
        button("Registrar série").assertIsDisplayed()
    }

    // Guards, not regressions: these held before #654 too, and are here so moving each step's bottom row
    // into its own slot can't lose one.

    @Test
    fun `a hold keeps Pause and Done on screen`() {
        show(running(plan(block(plank))))
        compose.onNodeWithText("Prancha").assertIsDisplayed()
        button("Pausar").assertIsDisplayed()
        button("Concluir").assertIsDisplayed()
    }

    @Test
    fun `a loaded-distance set keeps Pause and Done on screen, and its load a scroll away`() {
        val sled =
            Exercise(
                "sled",
                "Trenó",
                ExerciseConfig.LoadedDistance(50.0, sets = 3, restSec = 90.0, targetWeightKg = 140.0),
            )
        val all = exercises + sled
        val workout = Workout("w", "Pernas", listOf(block(sled)))
        show(running(RunnerPlan.Runnable(workout, all, buildSteps(workout, all))))
        button("Pausar").assertIsDisplayed()
        button("Concluir").assertIsDisplayed()
        compose.onRoot().performTouchInput { swipeUp(startY = centerY, endY = top) }
        button("Aumentar carga").assertIsDisplayed()
        button("Concluir").assertIsDisplayed()
    }

    @Test
    fun `an EMOM keeps Pause on screen`() {
        show(running(plan(block(everyMinute))))
        compose.onNodeWithText("Swing").assertIsDisplayed()
        button("Pausar").assertIsDisplayed()
    }

    @Test
    fun `a rest keeps its clock with Skip on screen`() {
        val plan = pushPlan()
        show(running(plan, started(plan).advanced()))
        compose.onNodeWithText("Pular descanso").assertIsDisplayed()
        compose.onNodeWithText("1:30").assertIsDisplayed()
    }
}
