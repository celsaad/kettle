package com.casco.kettle.shell.nav

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.casco.kettle.shell.files.LocalLatestFiles
import com.casco.kettle.shell.theme.KettleTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Library's list and detail from 840dp (#686), in the shell: a row opens its detail into the pane beside
 * the list, which stays in reach; back empties it; a detail opened anywhere else covers the panes; and
 * crossing 840dp moves a detail between the pane and the pushed layer with nothing lost. Library's list
 * is a stand-in that opens its rows as the real lists do ([LocalDetailPane]), and keeps something typed;
 * a detail is a stand-in that counts its taps, so a detail composed afresh shows it. [DetailPaneTest]
 * holds the navigator's side.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1000dp-h800dp")
class ShellPaneTest {
    @get:Rule
    val compose = shellRule()

    private lateinit var navigator: Navigator

    /** The window's width as the shell reads it, so a test can cross 840dp without a new activity. */
    private var windowWidth by mutableStateOf(1000.dp)

    private fun show(section: Section = Section.EXERCISES) {
        navigator = Navigator()
        // As [showShell] lays it out, with the window's width the test's to set.
        compose.runOnUiThread {
            val shell =
                ComposeView(compose.activity).apply {
                    setContent {
                        CompositionLocalProvider(
                            LocalLatestFiles provides readFiles(),
                            LocalSplashExit provides {},
                            LocalNavigator provides navigator,
                        ) {
                            KettleTheme(darkTheme = false) {
                                Windowed { ShellTestServices { Shell(navigator) { StandIn(it) } } }
                            }
                        }
                    }
                }
            compose.activity.setContentView(shell)
        }
        compose.waitForIdle()
        go { navigate(Route(Destination.Library, mapOf(SECTION to section.param))) }
    }

    private fun go(move: Navigator.() -> Unit) {
        compose.runOnUiThread { navigator.move() }
        compose.waitForIdle()
    }

    @Composable
    private fun Windowed(content: @Composable () -> Unit) {
        val real = LocalWindowInfo.current
        val density = LocalDensity.current
        val window =
            remember(real, density) {
                object : WindowInfo {
                    override val isWindowFocused get() = real.isWindowFocused
                    override val containerSize
                        get() = with(density) { IntSize(windowWidth.roundToPx(), 800.dp.roundToPx()) }
                }
            }
        CompositionLocalProvider(LocalWindowInfo provides window, content)
    }

    @Composable
    private fun StandIn(route: Route) =
        when (route.destination) {
            Destination.Library -> ListStandIn()
            Destination.ExerciseDetail, Destination.ProgramDetail -> DetailStandIn(route)
            else -> Text(standInName(route))
        }

    @Composable
    private fun ListStandIn() {
        val pane = LocalDetailPane.current
        val navigator = LocalNavigator.current
        val open = pane?.open ?: navigator::push
        var typed by rememberSaveable { mutableStateOf("") }
        Column {
            Text("Screen Library")
            Text("Typed $typed", Modifier.clickable { typed += "a" })
            for (id in listOf("swing", "press")) {
                val shown = if (pane?.shown == exercise(id)) " shown" else ""
                Text("Row $id$shown", Modifier.clickable(role = Role.Button) { open(exercise(id)) })
            }
        }
    }

    @Composable
    private fun DetailStandIn(route: Route) {
        var taps by remember { mutableIntStateOf(0) }
        Text("${standInName(route)} taps $taps", Modifier.clickable { taps++ })
    }

    private fun exercise(id: String) = Route(Destination.ExerciseDetail, mapOf("id" to id))

    private fun detail(
        id: String,
        taps: Int = 0,
    ) = compose.onNodeWithText("Screen ExerciseDetail $id taps $taps")

    private val emptyPane = "Choose an exercise to see it here."

    @Test
    fun `a row opens its detail into the pane beside the list, which stays in reach`() {
        show()

        compose.onNodeWithText("Row swing").performClick()

        val list = compose.onNodeWithText("Screen Library").assertIsDisplayed().getUnclippedBoundsInRoot()
        val shown = detail("swing").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(shown.left > list.right)
        compose.onNodeWithText("Row swing shown").assertIsDisplayed()
        compose.onNodeWithText(emptyPane).assertDoesNotExist()
        assertEquals(listOf(exercise("swing")), navigator.sheets)
        assertEquals(listOf("/library?section=exercises", "/exercise?id=swing"), navigator.saved())
    }

    @Test
    fun `back empties the pane`() {
        show()
        compose.onNodeWithText("Row swing").performClick()

        go { back() }

        detail("swing").assertDoesNotExist()
        compose.onNodeWithText(emptyPane).assertIsDisplayed()
        compose.onNodeWithText("Row swing").assertIsDisplayed()
    }

    @Test
    fun `another row replaces the detail, so one back empties the pane`() {
        show()
        compose.onNodeWithText("Row swing").performClick()

        compose.onNodeWithText("Row press").performClick()

        detail("press").assertIsDisplayed()
        detail("swing").assertDoesNotExist()
        go { back() }
        compose.onNodeWithText(emptyPane).assertIsDisplayed()
    }

    @Test
    fun `a detail-to-detail link stacks in the pane, and back goes down it`() {
        show()
        compose.onNodeWithText("Row swing").performClick()
        detail("swing").performClick()

        go { push(Route(Destination.ProgramDetail, mapOf("programId" to "strength"))) }

        compose.onNodeWithText("Screen ProgramDetail strength taps 0").assertIsDisplayed()
        compose.onNodeWithText("Screen Library").assertIsDisplayed()
        go { back() }
        detail("swing", taps = 1).assertIsDisplayed()
    }

    @Test
    fun `a detail opened from Today covers the window beside the rail`() {
        show()
        go { navigate(Route(Destination.Today)) }

        go { push(exercise("swing")) }

        detail("swing").assertIsDisplayed()
        compose.onNodeWithText("Screen Today").assertDoesNotExist()
        compose.onNodeWithText(emptyPane).assertDoesNotExist()
    }

    @Test
    fun `Settings over the pane covers the list and the pane`() {
        show()
        compose.onNodeWithText("Row swing").performClick()

        go { push(Route(Destination.Settings)) }

        compose.onNodeWithText("Screen Settings").assertIsDisplayed()
        compose.onNodeWithText("Screen Library").assertDoesNotExist()
        detail("swing").assertDoesNotExist()
        go { back() }
        detail("swing").assertIsDisplayed()
        compose.onNodeWithText("Screen Library").assertIsDisplayed()
    }

    @Test
    fun `Workouts has no pane, since its rows open a sheet`() {
        show(Section.WORKOUTS)

        compose.onNodeWithText(emptyPane).assertDoesNotExist()
        compose.onNodeWithText("Choose a program to see it here.").assertDoesNotExist()
    }

    @Test
    fun `Programs' empty pane names a program`() {
        show(Section.PROGRAMS)

        compose.onNodeWithText("Choose a program to see it here.").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w700dp-h800dp")
    fun `under 840dp a row's detail is pushed over the list`() {
        windowWidth = 700.dp
        show()

        compose.onNodeWithText("Row swing").performClick()

        detail("swing").assertIsDisplayed()
        compose.onNodeWithText("Screen Library").assertDoesNotExist()
        compose.onNodeWithText(emptyPane).assertDoesNotExist()
    }

    @Test
    fun `crossing 840dp moves the detail between the pane and the pushed layer, with nothing lost`() {
        show()
        compose.onNodeWithText("Typed ").performClick()
        compose.onNodeWithText("Row swing").performClick()
        detail("swing").performClick()

        windowWidth = 700.dp
        compose.waitForIdle()
        // Narrowed: the detail is pushed over the list, the same screen, still the stack's one entry.
        detail("swing", taps = 1).assertIsDisplayed()
        compose.onNodeWithText("Screen Library").assertDoesNotExist()
        assertEquals(listOf(exercise("swing")), navigator.sheets)

        windowWidth = 1000.dp
        compose.waitForIdle()
        detail("swing", taps = 1).assertIsDisplayed()
        compose.onNodeWithText("Typed a").assertIsDisplayed()
        compose.onNodeWithText("Row swing shown").assertIsDisplayed()
    }

    /** Narrowed with a detail open, then widened: the pushed detail moves into the pane, as it was. */
    @Test
    fun `widening moves a detail pushed over the list into the pane`() {
        windowWidth = 700.dp
        show()
        compose.onNodeWithText("Typed ").performClick()
        compose.onNodeWithText("Row swing").performClick()
        detail("swing").performClick()
        compose.onNodeWithText("Screen Library").assertDoesNotExist()

        windowWidth = 1000.dp
        compose.waitForIdle()

        val list = compose.onNodeWithText("Screen Library").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(detail("swing", taps = 1).assertIsDisplayed().getUnclippedBoundsInRoot().left > list.right)
        compose.onNodeWithText("Typed a").assertIsDisplayed()
        assertEquals(listOf(exercise("swing")), navigator.sheets)
    }

    /** 840dp is Android's expanded width, where the pane starts. */
    @Test
    @Config(qualifiers = "w840dp-h800dp")
    fun `the pane starts at 840dp`() {
        windowWidth = 840.dp
        show()

        compose.onNodeWithText("Row swing").performClick()

        compose.onNodeWithText("Screen Library").assertIsDisplayed()
        detail("swing").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "pt-w1000dp-h800dp")
    fun `the empty pane is translated`() {
        show()

        compose.onNodeWithText("Escolha um exercício para vê-lo aqui.").assertIsDisplayed()
    }
}
