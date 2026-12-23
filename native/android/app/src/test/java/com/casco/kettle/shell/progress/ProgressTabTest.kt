package com.casco.kettle.shell.progress

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.casco.kettle.shell.nav.LocalNavigator
import com.casco.kettle.shell.nav.LocalWindowGroup
import com.casco.kettle.shell.nav.Navigator
import com.casco.kettle.shell.nav.Route
import com.casco.kettle.shell.nav.Section
import com.casco.kettle.shell.nav.Tab
import com.casco.kettle.shell.nav.WidthGroup
import com.casco.kettle.shell.nav.WindowGroup
import com.casco.kettle.shell.nav.tabRoute
import com.casco.kettle.shell.theme.KettleTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The Progress tab (#414): its heading, then Overview and Sessions as tabs, over stand-ins for the
 * screens. In `pt`, so a hardcoded English label would show (AGENTS.md).
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-w1000dp-h800dp")
class ProgressTabTest {
    @get:Rule
    val compose = createComposeRule()

    private val navigator = Navigator()
    private var group by mutableStateOf(WindowGroup.Phone)
    private var fontScale by mutableStateOf(1f)

    private fun show(screen: @Composable (Section) -> Unit = { Text("screen ${it.name}") }) =
        compose.setContent {
            KettleTheme(darkTheme = false) {
                val density = Density(LocalDensity.current.density, fontScale)
                CompositionLocalProvider(
                    LocalNavigator provides navigator,
                    LocalWindowGroup provides group,
                    LocalDensity provides density,
                ) {
                    ProgressTab(navigator.tabRoute(Tab.Progress), screen)
                }
            }
        }

    private fun tab(label: String) = compose.onNode(hasText(label) and isSelectable())

    @Test
    fun `opens on Overview, under its heading, with Sessions beside it`() {
        navigator.select(Tab.Progress)
        show()

        compose.onNodeWithText("Progresso").assert(isHeading())
        tab("Visão geral").assertIsSelected().assertHeightIsAtLeast(48.dp)
        tab("Sessões").assertIsNotSelected()
        compose.onNodeWithText("screen OVERVIEW").assertExists()
    }

    @Test
    fun `a tab moves the route to its section`() {
        navigator.select(Tab.Progress)
        show()

        tab("Sessões").performClick()

        assertEquals(Route.of(Section.SESSIONS), navigator.tabRoute(Tab.Progress))
    }

    /** With room for both (#685): side by side, each under its heading, and no tabs. */
    @Test
    fun `with room for both, the sections show side by side, without tabs`() {
        group = WindowGroup(WidthGroup.Medium, short = false)
        navigator.select(Tab.Progress)
        show()

        compose.onNodeWithText("screen OVERVIEW").assertExists()
        compose.onNodeWithText("screen SESSIONS").assertExists()
        compose.onNodeWithText("Visão geral").assert(isHeading())
        compose.onNodeWithText("Sessões").assert(isHeading())
        compose.onAllNodes(isSelectable()).assertCountEquals(0)
        val overview = compose.onNodeWithText("screen OVERVIEW").getUnclippedBoundsInRoot()
        val sessions = compose.onNodeWithText("screen SESSIONS").getUnclippedBoundsInRoot()
        assertTrue("Sessions is beside Overview", sessions.left >= overview.right)
    }

    /** A link to Sessions still lands on it, and narrowed, the tabs come back on it. */
    @Test
    fun `a link to a section keeps it as the route, and narrowing shows its tab`() {
        group = WindowGroup(WidthGroup.Wide, short = false)
        navigator.navigate(Route.of(Section.SESSIONS))
        show()

        group = WindowGroup.Phone
        compose.waitForIdle()
        assertEquals(Route.of(Section.SESSIONS).path, navigator.saved().first())
        tab("Sessões").assertIsSelected()
        compose.onNodeWithText("screen SESSIONS").assertExists()
        compose.onNodeWithText("screen OVERVIEW").assertDoesNotExist()
    }

    /** The section on screen keeps its scroll when the window crosses between tabs and side by side, either way. */
    @Test
    fun `a crossing keeps the section's scroll`() {
        group = WindowGroup(WidthGroup.Medium, short = false)
        navigator.select(Tab.Progress)
        show { section ->
            LazyColumn(Modifier.testTag("list ${section.name}")) {
                items(60) { Text("${section.name} row $it", Modifier.height(40.dp)) }
            }
        }
        compose.onNodeWithTag("list OVERVIEW").performScrollToIndex(40)
        compose.onNodeWithText("OVERVIEW row 40").assertIsDisplayed()

        for (next in listOf(WindowGroup.Phone, WindowGroup(WidthGroup.Wide, short = false))) {
            group = next
            compose.waitForIdle()
            compose.onNodeWithText("OVERVIEW row 40").assertIsDisplayed()
        }
    }

    /**
     * The section the route doesn't name keeps its scroll too: scrolled side by side, narrowed off screen,
     * then widened again, it's where it was.
     */
    @Test
    fun `narrowing and widening keeps the other section's scroll`() {
        group = WindowGroup(WidthGroup.Medium, short = false)
        navigator.select(Tab.Progress)
        show { section ->
            LazyColumn(Modifier.testTag("list ${section.name}")) {
                items(60) { Text("${section.name} row $it", Modifier.height(40.dp)) }
            }
        }
        compose.onNodeWithTag("list SESSIONS").performScrollToIndex(40)

        group = WindowGroup.Phone
        compose.waitForIdle()
        compose.onNodeWithText("SESSIONS row 40").assertDoesNotExist()
        group = WindowGroup(WidthGroup.Medium, short = false)
        compose.waitForIdle()
        compose.onNodeWithText("SESSIONS row 40").assertIsDisplayed()
    }

    /**
     * Side by side only when each section has room for its text: at 700dp with 200% text a column would get
     * under 320dp × 2, so the tabs stay, as they do on a phone.
     */
    @Test
    @Config(qualifiers = "pt-w700dp-h900dp")
    fun `with large text a medium window keeps the tabs`() {
        group = WindowGroup(WidthGroup.Medium, short = false)
        fontScale = 2f
        navigator.select(Tab.Progress)
        show()

        tab("Visão geral").assertIsSelected()
        compose.onNodeWithText("screen SESSIONS").assertDoesNotExist()
    }
}
