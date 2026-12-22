package com.casco.kettle.shell.nav

import androidx.compose.material3.Text
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The tabs as a rail from 600dp wide (#683): beside the tab and its pushed screens, under its sheets. Each
 * route draws a stand-in naming it, as in [ShellTest], which holds the bar at a phone's width.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w600dp-h800dp")
class ShellRailTest {
    @get:Rule
    val compose = shellRule()

    private lateinit var navigator: Navigator
    private val reselected = mutableListOf<Tab>()

    private fun show() {
        navigator = Navigator(onReselect = reselected::add)
        compose.showShell(navigator) { Text(standInName(it)) }
    }

    private fun go(move: Navigator.() -> Unit) {
        compose.runOnUiThread { navigator.move() }
        compose.waitForIdle()
    }

    private fun tab(label: String) =
        compose.onNode(hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))

    @Test
    fun `the tabs are a rail down the start edge, with nothing at the foot`() {
        show()

        val tabs = listOf("Today", "Library", "Progress").map { tab(it).getUnclippedBoundsInRoot() }
        val screen = compose.onNodeWithText("Screen Today").getUnclippedBoundsInRoot()
        // Stacked top to bottom in the window's top half, at its start, and left of the screen.
        assertTrue(tabs.zipWithNext().all { (above, below) -> above.bottom <= below.top })
        assertTrue(tabs.all { it.left < 100.dp && it.right <= screen.left && it.bottom < 400.dp })
        tab("Today").assertIsSelected()
    }

    @Test
    fun `a pushed screen sits beside the rail, which shows the tab it was pushed from`() {
        show()
        tab("Library").performClick()
        go { push(Route(Destination.ExerciseDetail, mapOf("id" to "kb-swing"))) }

        compose.onNodeWithText("Screen ExerciseDetail kb-swing").assertIsDisplayed()
        tab("Library").assertIsDisplayed().assertIsSelected()
        tab("Today").assertIsNotSelected()
        val rail = tab("Library").getUnclippedBoundsInRoot()
        val pushed = compose.onNodeWithText("Screen ExerciseDetail kb-swing").getUnclippedBoundsInRoot()
        assertTrue(pushed.left >= rail.right)
    }

    @Test
    fun `another tab over a pushed screen closes it and goes there`() {
        show()
        go { push(Route(Destination.Settings)) }

        tab("Progress").performClick()

        assertEquals(Tab.Progress, navigator.tab)
        assertEquals(Place.Tab, navigator.place)
        compose.onNodeWithText("Screen Progress").assertIsDisplayed()
        compose.onNodeWithText("Screen Settings").assertDoesNotExist()
        tab("Progress").assertIsSelected()
    }

    @Test
    fun `the current tab over a pushed screen closes it to the tab's own screen, not a reselect`() {
        show()
        go { push(Route(Destination.Settings)) }

        tab("Today").performClick()

        assertEquals(Tab.Today, navigator.tab)
        assertEquals(Place.Tab, navigator.place)
        assertEquals(emptyList<Tab>(), reselected)
        compose.onNodeWithText("Screen Today").assertIsDisplayed()
    }

    @Test
    fun `the current tab with nothing over it is still a reselect`() {
        show()

        tab("Today").performClick()

        assertEquals(listOf(Tab.Today), reselected)
    }

    @Test
    fun `a sheet covers the rail, which takes no tap under it`() {
        show()
        val railTab = tab("Progress").getUnclippedBoundsInRoot()
        go { push(Route(Destination.Support)) }

        // Out of TalkBack's reach, and a tap where the tab is drawn lands on nothing.
        tab("Progress").assertDoesNotExist()
        tapAt(railTab)
        compose.waitForIdle()

        assertEquals(Tab.Today, navigator.tab)
        assertEquals(Route(Destination.Support), navigator.sheet)
    }

    /** A tap at the middle of [bounds], whatever is drawn there. */
    private fun tapAt(bounds: DpRect) {
        val x = (bounds.left + bounds.right) / 2
        val y = (bounds.top + bounds.bottom) / 2
        compose.onRoot().performTouchInput { click(Offset(x.toPx(), y.toPx())) }
    }

    /**
     * "Open it" on an editor's taken name pushes the detail over the editor's sheet. A live rail there would
     * close the editor, its draft with it, in one tap; so the sheet under the pushed screen keeps it inert,
     * and the pushed screen still sits beside it.
     */
    @Test
    fun `a pushed screen over an editor's sheet leaves the rail covered, and sits beside it`() {
        show()
        val railTab = tab("Progress").getUnclippedBoundsInRoot()
        go { push(Route(Destination.ExerciseEditor, mapOf("id" to "kb-swing"))) }
        go { push(Route(Destination.ExerciseDetail, mapOf("id" to "kb-swing"))) }

        tab("Progress").assertDoesNotExist()
        tapAt(railTab)
        compose.waitForIdle()
        assertEquals(Tab.Today, navigator.tab)
        assertEquals(2, navigator.entries.size)

        val pushed = compose.onNodeWithText("Screen ExerciseDetail kb-swing").getUnclippedBoundsInRoot()
        assertTrue(pushed.left >= railTab.right)
    }

    @Test
    fun `every rail tab is at least 48dp each way`() {
        show()

        for (label in listOf("Today", "Library", "Progress")) {
            val bounds = tab(label).getUnclippedBoundsInRoot()
            assertTrue(label, bounds.width >= 48.dp && bounds.height >= 48.dp)
        }
    }

    /** The rail's labels are the bar's, so they come from the bundles: driven in `pt`, they can't be literals. */
    @Test
    @Config(qualifiers = "pt-w600dp-h800dp")
    fun `the rail is translated`() {
        show()

        tab("Hoje").assertIsSelected()
        tab("Biblioteca").assertIsNotSelected()
        tab("Progresso").assertIsNotSelected()
    }
}
