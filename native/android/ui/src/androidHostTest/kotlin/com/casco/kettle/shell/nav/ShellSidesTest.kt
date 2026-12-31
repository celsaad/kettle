package com.casco.kettle.shell.nav

import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What stands at the window's side (#797): a closed iPhone Duo has its camera, clock and battery down the right,
 * where the sheet's × was drawn under them and couldn't be tapped. Every place the shell puts a screen is
 * shown with [SIDE] taken off one side, and each stand-in fills the room it's given.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w466dp-h678dp-mdpi")
class ShellSidesTest {
    @get:Rule
    val compose = shellRule()

    private val exercise = Route(Destination.ExerciseDetail, mapOf("id" to "kb-swing"))
    private val support = Route(Destination.Support)

    private lateinit var navigator: Navigator

    private fun show(vararg stack: Route) {
        navigator = Navigator()
        val shell = compose.showShell(navigator) { Box(Modifier.fillMaxSize().testTag(standInName(it))) }
        inset(shell, Insets.of(0, 0, SIDE, 0))
        for (route in stack) {
            compose.runOnUiThread { navigator.push(route) }
            compose.waitForIdle()
        }
    }

    /** [sides] is in pixels, which at mdpi are dp. */
    private fun inset(
        view: View,
        sides: Insets,
        keyboard: Int = 0,
    ) {
        val insets =
            WindowInsetsCompat
                .Builder()
                .setInsets(WindowInsetsCompat.Type.displayCutout(), sides)
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, keyboard))
                .build()
        compose.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(view, insets) }
        compose.waitForIdle()
    }

    private fun screen(route: Route) = compose.onNodeWithTag(standInName(route))

    private fun assertEndsAt(
        right: Int,
        node: SemanticsNodeInteraction,
    ) = assertEquals(right.dp, node.getUnclippedBoundsInRoot().right)

    @Test
    fun `a tab and its bar stay clear of the side`() {
        show()

        assertEndsAt(466 - SIDE, screen(Route(Destination.Today)))
        assertTrue(compose.onNode(hasText("Progress")).getUnclippedBoundsInRoot().right <= (466 - SIDE).dp)
    }

    @Test
    fun `a pushed screen stays clear of the side`() {
        show(exercise)

        assertEndsAt(466 - SIDE, screen(exercise))
    }

    @Test
    fun `a sheet and its close button stay clear of the side`() {
        show(support)

        assertEndsAt(466 - SIDE, screen(support))
        val close = compose.onNodeWithContentDescription("Close").getUnclippedBoundsInRoot()
        assertTrue("the × ends at ${close.right}", close.right <= (466 - SIDE).dp)
    }

    /** Wide enough for the rail, and beside it. */
    @Test
    @Config(qualifiers = "w669dp-h951dp-mdpi")
    fun `a pushed screen beside the rail stays clear of the side`() {
        show(exercise)

        assertEndsAt(669 - SIDE, screen(exercise))
        val rail = compose.onNode(hasText("Library")).getUnclippedBoundsInRoot()
        assertTrue(rail.right <= screen(exercise).getUnclippedBoundsInRoot().left)
    }

    /** Over a sheet it's laid out over the whole window, outside the row that clears the rest. */
    @Test
    fun `a screen pushed over a sheet stays clear of the side`() {
        show(support, exercise)

        assertEndsAt(466 - SIDE, screen(exercise))
    }

    /** To where it is off the window: any less and it stops, then vanishes, with [SIDE] of it still showing. */
    @Test
    fun `a pushed screen slides by the whole window, the side included`() {
        show()

        assertEquals(466f, navigator.motion.endward)
    }

    /** The keyboard slides in over many frames, and the shell stands behind every editor. */
    @Test
    fun `the keyboard doesn't compose what reads the sides again`() {
        val page = ComposeView(compose.activity)
        val read = mutableListOf<Int>()
        compose.runOnUiThread {
            page.setContent { read += widthOfSides() }
            compose.activity.setContentView(page)
        }
        compose.waitForIdle()
        inset(page, Insets.of(0, 0, SIDE, 0))

        for (height in 50..250 step 50) inset(page, Insets.of(0, 0, SIDE, 0), keyboard = height)

        assertEquals(listOf(0, SIDE), read)
    }

    /** Its own edge and not only what is on it, or its background would be drawn over the rail. */
    @Test
    fun `what is laid beside the rail starts where the rail ends, with the side on the rail's`() {
        val page = ComposeView(compose.activity)
        compose.runOnUiThread {
            page.setContent { BesideRail(railWidth = 80) { Box(Modifier.fillMaxSize().testTag("page")) } }
            compose.activity.setContentView(page)
        }
        compose.waitForIdle()
        inset(page, Insets.of(SIDE, 0, 0, 0))

        assertEquals((SIDE + 80).dp, compose.onNodeWithTag("page").getUnclippedBoundsInRoot().left)
    }

    /** A wide window's sheet keeps its width and is centred in what the side leaves, not in the whole window. */
    @Test
    @Config(qualifiers = "w950dp-h669dp-mdpi")
    fun `a centred sheet is centred between the sides`() {
        show(support)

        val sheet = screen(support).getUnclippedBoundsInRoot()
        assertEquals(SheetMaxWidth, sheet.right - sheet.left)
        assertEquals((950 - SIDE).dp, sheet.left + sheet.right)
    }

    private companion object {
        const val SIDE = 84
    }
}
