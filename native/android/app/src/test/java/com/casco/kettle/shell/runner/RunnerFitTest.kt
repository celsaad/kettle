package com.casco.kettle.shell.runner

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.casco.kettle.domain.CircuitMember
import com.casco.kettle.domain.WorkoutBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The runner fitting a wide or landscape window (#684): which layout each step takes at 840dp and at 600dp,
 * the number fitted to its room while the controls stay at 1x, and a resize mid-step keeping the step.
 * [RunnerShortWindowTest] holds short windows, which keep a phone's layout at any width.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-w1280dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RunnerFitTest : RunnerScreenHarness() {
    /** Bounds after every layer's transform: a fitted number's unclipped bounds keep its unscaled size. */
    private fun SemanticsNodeInteraction.drawn(): DpRect =
        with(compose.density) {
            val rect = fetchSemanticsNode().boundsInRoot
            DpRect(rect.left.toDp(), rect.top.toDp(), rect.right.toDp(), rect.bottom.toDp())
        }

    private fun bounds(label: String): DpRect = button(label).drawn()

    private fun textBounds(text: String): DpRect = compose.onNodeWithText(text).drawn()

    @Test
    fun `from 840dp the reps step puts Log set left of the counter`() {
        show(running(plan(block(squat))))

        val log = bounds("Registrar série")
        val more = bounds("Aumentar Repetições")
        assertTrue("Log set ends before the counter starts", log.right <= more.left)
    }

    @Test
    @Config(qualifiers = "pt-w700dp-h900dp")
    fun `between 600 and 840dp the reps step stacks the counter above Log set`() {
        show(running(plan(block(squat))))

        val log = bounds("Registrar série")
        val more = bounds("Aumentar Repetições")
        assertTrue("the counter is above Log set", more.bottom <= log.top)
    }

    /** One centred clock, as the timer apps draw it (#679), not split however wide the window. */
    @Test
    fun `a hold is one centred clock with its controls under it`() {
        show(running(plan(block(plank))))

        // The seconds and their unit, centred as one.
        val clock = textBounds("0")
        val unit = textBounds("s")
        val pause = bounds("Pausar")
        assertEquals(640f, ((clock.left + unit.right) / 2).value, 8f)
        assertTrue("Pause is under the clock", clock.bottom <= pause.top)
    }

    @Test
    fun `the number grows to fit the window, the controls don't`() {
        show(running(plan(block(plank))))
        val wide = textBounds("0").height
        val pauseWide = bounds("Pausar").height

        width = 400.dp
        compose.waitForIdle()
        val phone = textBounds("0").height
        val pausePhone = bounds("Pausar").height

        assertTrue("the clock grew ($phone to $wide)", wide >= phone * 1.5f)
        assertEquals(pausePhone.value, pauseWide.value, 1f)
    }

    /** What sets the number sits under it unscaled: the rest's −15s, the EMOM's reps stepper. */
    @Test
    fun `the controls under a growing clock stay at 1x`() {
        val rested = plan(block(squat))
        show(running(rested, started(rested).advanced()))
        val cutWide = bounds("−15s").height
        val clockWide = textBounds("1:30").height
        show(running(plan(block(everyMinute))))
        val stepperWide = textBounds("Reps neste minuto").height

        width = 400.dp
        show(running(rested, started(rested).advanced()))
        compose.waitForIdle()
        assertTrue("the clock grew", clockWide >= textBounds("1:30").height * 1.5f)
        assertEquals(bounds("−15s").height.value, cutWide.value, 1f)
        show(running(plan(block(everyMinute))))
        compose.waitForIdle()
        assertEquals(textBounds("Reps neste minuto").height.value, stepperWide.value, 1f)
    }

    @Test
    fun `controls are at most 520dp wide`() {
        show(running(plan(block(squat))))
        assertTrue(bounds("Registrar série").width <= 520.dp)

        show(running(plan(block(plank))))
        assertTrue(bounds("Pausar").width <= 520.dp)
    }

    /** Scaled in its layer, the number is still one node for TalkBack, and still a button. */
    @Test
    fun `the fitted counter reads once`() {
        show(running(plan(block(squat))))

        compose
            .onAllNodes(hasContentDescription("Reps concluídas: 5. Toque para inserir um valor exato."))
            .assertCountEquals(1)
    }

    /** Capped as the shell's sheets are: full width, a tablet's End early put its buttons a metre apart. */
    @Test
    fun `the end-session sheet is capped`() {
        show(running(plan(block(squat))))
        back()

        compose.onNodeWithText("Encerrar o treino agora?").assertIsDisplayed()
        assertTrue(bounds("Continuar").width <= 640.dp)
    }

    /**
     * A window dragged across 840dp and 600dp mid-step (#684): the step, its reps and a load a tap revealed
     * all stay, since the layouts share the step's slots.
     */
    @Test
    fun `a resize mid-step keeps the step and what was entered`() {
        val circuit =
            plan(
                WorkoutBlock.Circuit(
                    rounds = 2,
                    members = listOf(CircuitMember(squat.id), CircuitMember(extras[0].id)),
                ),
            )
        val member = started(circuit).advanced().withReps(12)
        width = 400.dp
        show(running(circuit, member))
        button("Adicionar carga").performClick()
        button("Aumentar carga").assertIsDisplayed()

        for (next in listOf(1000.dp, 700.dp, 400.dp)) {
            width = next
            compose.waitForIdle()
            compose.onNodeWithText("Búlgaro").assertIsDisplayed()
            compose.onNodeWithText("12").assertIsDisplayed()
            button("Aumentar carga").assertIsDisplayed()
        }
    }

    /**
     * Just past the short cut-off at 200% text the counter can't fit even at 1x: the step scrolls, as a phone's
     * does, rather than draw it over the load above and the effort below.
     */
    @Test
    @Config(qualifiers = "pt-w700dp-h600dp")
    fun `a middle that can't fit at 1x scrolls rather than overlap`() {
        fontScale = 2f
        show(running(plan(block(squat))))

        val counter = compose.onNode(hasContentDescription("Reps concluídas", substring = true)).drawn()
        assertTrue("the load is above the counter", bounds("Aumentar carga").bottom <= counter.top)
        // Unclipped: scrolled below the room, its drawn bounds are empty.
        val effort = compose.onNodeWithText("Esforço · opcional").getUnclippedBoundsInRoot()
        assertTrue("the effort is below it", effort.top >= counter.bottom)
    }

    /** The top's controls are capped as the rest are: a load's − and + don't sit a window apart. */
    @Test
    @Config(qualifiers = "pt-w700dp-h900dp")
    fun `the top's load is at most 520dp across`() {
        show(running(plan(block(squat))))
        assertTrue(bounds("Aumentar carga").right - bounds("Diminuir carga").left <= 520.dp)
    }

    /** A timed step across both width classes keeps its clock and what's under it. */
    @Test
    fun `a resize mid-rest keeps the clock and its controls`() {
        val rested = plan(block(squat))
        width = 400.dp
        show(running(rested, started(rested).advanced()))
        for (next in listOf(1000.dp, 700.dp, 400.dp)) {
            width = next
            compose.waitForIdle()
            compose.onNodeWithText("1:30").assertIsDisplayed()
            button("−15s").assertIsDisplayed()
        }
    }

    /** The capped top and what's under it share one column: a load's − lines up with Back. */
    @Test
    @Config(qualifiers = "pt-w700dp-h900dp")
    fun `the top lines up with the controls below it`() {
        show(running(plan(block(squat))))
        assertEquals(bounds("Voltar").left.value, bounds("Diminuir carga").left.value, 1f)
    }

    /**
     * What `under` remembers survives a resize: an AMRAP opened with a load keeps its load control at 0, which
     * a recreated slot would drop, deciding afresh from the 0.
     */
    @Test
    fun `a resize keeps an interval's load on screen at 0`() {
        val loaded = plan(block(grinder))
        val opened = started(loaded).withWeight(20.0)
        width = 400.dp
        show(running(loaded, opened))
        show(running(loaded, opened.withWeight(0.0)))
        button("Aumentar carga").assertIsDisplayed()
        for (next in listOf(1000.dp, 700.dp, 400.dp)) {
            width = next
            compose.waitForIdle()
            button("Aumentar carga").assertIsDisplayed()
        }
    }
}
