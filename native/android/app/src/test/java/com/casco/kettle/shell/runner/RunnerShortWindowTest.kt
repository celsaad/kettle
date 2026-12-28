package com.casco.kettle.shell.runner

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithText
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

    private val sled =
        Exercise(
            "sled",
            "Trenó",
            ExerciseConfig.LoadedDistance(50.0, sets = 3, restSec = 90.0, targetWeightKg = 140.0),
        )

    private fun sledPlan(): RunnerPlan.Runnable {
        val all = exercises + sled
        val workout = Workout("w", "Pernas", listOf(block(sled)))
        return RunnerPlan.Runnable(workout, all, buildSteps(workout, all))
    }

    @Test
    fun `a loaded-distance set keeps Pause and Done on screen, and its load within reach`() {
        show(running(sledPlan()))
        button("Pausar").assertIsDisplayed()
        button("Concluir").assertIsDisplayed()
        // Scrolled to rather than swiped: in a short room the load leads the clock (#730), so it may already be there.
        button("Aumentar carga").performScrollTo().assertIsDisplayed()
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

    /** [label]'s control ends above where the bottom row starts, at [main], on the first screen. */
    private fun assertAbove(
        label: String,
        main: String,
    ) {
        val row = button(main).assertIsDisplayed().getUnclippedBoundsInRoot()
        val control = button(label).assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("$label ends at ${control.bottom}, $main starts at ${row.top}", control.bottom <= row.top)
    }

    // At 320×480dp and 200% text, less the bars (#730): the main action takes its own line over Back, and what
    // the step logs came a scroll below the clock. In a short room it comes straight after the exercise's name.

    /** An EMOM with a two-line note, as the seed's has: the note is what filled the scroll on the device (#730). */
    private val emomWithNote =
        Exercise(
            "emom-note",
            "Flexões EMOM",
            ExerciseConfig.Emom(60.0, 5.0, 10),
            notes = "A cada minuto no minuto: 8 flexões, depois descanse até o próximo minuto começar.",
        )

    @Test
    @Config(qualifiers = "pt-w320dp-h440dp")
    fun `at 200 percent text on a small phone an EMOM's reps this minute sit above Pause, note and all`() {
        fontScale = 2f
        val all = exercises + emomWithNote
        val workout = Workout("w", "Pernas", listOf(block(emomWithNote)))
        show(running(RunnerPlan.Runnable(workout, all, buildSteps(workout, all))))
        assertAbove("Diminuir Reps neste minuto", "Pausar")
        assertAbove("Aumentar Reps neste minuto", "Pausar")
        // The number itself, not just −/+ (#741): the name squeezed between them wrapped to two lines at 200%
        // and pushed the value under the fade. It reads above the row now, said once, by the value's button.
        val value =
            compose
                .onNode(
                    hasContentDescription("Reps neste minuto: 10", substring = true),
                ).getUnclippedBoundsInRoot()
        val main = button("Pausar").getUnclippedBoundsInRoot()
        assertTrue("the value ends at ${value.bottom}, Pause starts at ${main.top}", value.bottom <= main.top)
        compose.onAllNodesWithText("Reps neste minuto").assertCountEquals(0)
    }

    /** [label]'s control is on screen and starts above where the bottom row does, at [main]. */
    private fun assertStartsAbove(
        label: String,
        main: String,
    ) {
        val row = button(main).assertIsDisplayed().getUnclippedBoundsInRoot()
        val control = button(label).assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("$label starts at ${control.top}, $main at ${row.top}", control.top < row.top)
    }

    // A loaded distance's top alone, a two-line step label at 200% text, the name and Sets and Swap, filled a
    // short room's scroll, so its load comes straight after the name (#730). In a 480dp window it fits whole;
    // at 440dp, a 480dp phone less its bars, it's on screen and starts above Pause, its −/+ cut by the edge.

    @Test
    @Config(qualifiers = "pt-w320dp-h480dp")
    fun `at 200 percent text in a 480dp window a loaded distance's load sits above Pause`() {
        fontScale = 2f
        show(running(sledPlan()))
        assertAbove("Diminuir carga", "Pausar")
        assertAbove("Aumentar carga", "Pausar")
    }

    @Test
    @Config(qualifiers = "pt-w320dp-h440dp")
    fun `at 200 percent text on a small phone a loaded distance's load is on screen`() {
        fontScale = 2f
        show(running(sledPlan()))
        assertStartsAbove("Diminuir carga", "Pausar")
        assertStartsAbove("Aumentar carga", "Pausar")
    }

    @Test
    @Config(qualifiers = "pt-w320dp-h480dp")
    fun `at 200 percent text in a 480dp window the next set's load sits above Skip rest`() {
        fontScale = 2f
        val plan = sledPlan()
        show(running(plan, started(plan).advanced()))
        assertAbove("Diminuir carga", "Pular descanso")
        assertAbove("Aumentar carga", "Pular descanso")
    }

    @Test
    @Config(qualifiers = "pt-w320dp-h440dp")
    fun `at 200 percent text on a small phone the next set's load is on screen`() {
        fontScale = 2f
        val plan = sledPlan()
        show(running(plan, started(plan).advanced()))
        assertStartsAbove("Diminuir carga", "Pular descanso")
        assertStartsAbove("Aumentar carga", "Pular descanso")
    }

    /** A guard, not a regression: the clock is what a rest is for, so −15s and +30s stay under it (#730). */
    @Test
    @Config(qualifiers = "pt-w320dp-h440dp")
    fun `at 200 percent text on a small phone a rest keeps its clock above −15s`() {
        fontScale = 2f
        val plan = sledPlan()
        show(running(plan, started(plan).advanced()))
        val clock = compose.onNodeWithText("1:30").getUnclippedBoundsInRoot()
        val cut = button("−15s").getUnclippedBoundsInRoot()
        assertTrue("the clock ends at ${clock.bottom}, −15s starts at ${cut.top}", clock.bottom <= cut.top)
    }

    /** A guard: past the short cut-off an EMOM's reps this minute read under the clock, drawn once. */
    @Test
    @Config(qualifiers = "pt-w411dp-h800dp")
    fun `in a room past the cut-off an EMOM's reps this minute stay under the clock`() {
        val all = exercises + emomWithNote
        val workout = Workout("w", "Pernas", listOf(block(emomWithNote)))
        show(running(RunnerPlan.Runnable(workout, all, buildSteps(workout, all))))
        val clock = compose.onNodeWithText("1:00").getUnclippedBoundsInRoot()
        val stepper = button("Aumentar Reps neste minuto").getUnclippedBoundsInRoot()
        assertTrue(
            "the clock ends at ${clock.bottom}, the stepper starts at ${stepper.top}",
            clock.bottom <= stepper.top,
        )
    }

    /** A guard: past the short cut-off each load reads under its clock, as it always has, and is drawn once. */
    @Test
    @Config(qualifiers = "pt-w411dp-h800dp")
    fun `in a room past the cut-off a loaded distance's loads stay under their clocks`() {
        val plan = sledPlan()
        show(running(plan))
        val clock = compose.onNodeWithText("0:00").getUnclippedBoundsInRoot()
        val load = button("Aumentar carga").getUnclippedBoundsInRoot()
        assertTrue("the clock ends at ${clock.bottom}, the load starts at ${load.top}", clock.bottom <= load.top)

        show(running(plan, started(plan).advanced()))
        val rest = compose.onNodeWithText("1:30").getUnclippedBoundsInRoot()
        val next = button("Aumentar carga").getUnclippedBoundsInRoot()
        assertTrue("the rest ends at ${rest.bottom}, the next load starts at ${next.top}", rest.bottom <= next.top)
    }
}
