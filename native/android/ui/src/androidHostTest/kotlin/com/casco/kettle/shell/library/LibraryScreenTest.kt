package com.casco.kettle.shell.library

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.Exercise
import com.casco.kettle.domain.ExerciseConfig
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.Preferences
import com.casco.kettle.domain.SessionLog
import com.casco.kettle.domain.ThemePreference
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.shell.files.FakeStoredFiles
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.nav.Destination
import com.casco.kettle.shell.nav.Route
import com.casco.kettle.shell.nav.Tab
import com.casco.kettle.shell.theme.KettleTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Library (#234), on the harness recipe (#193): in `pt`,
 * since an English assertion passes a hardcoded English string, with the library faked behind
 * [StoredFiles] and every route and export heard through parameters. Also: the filter chips'
 * role and state, a target in pounds, what each control sends, the targets' size and re-tap-to-top.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt")
class LibraryScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val opened = mutableListOf<Route>()
    private val reselects = MutableSharedFlow<Tab>(extraBufferCapacity = 1)

    /** The route Library's pane shows (#686): state, so a test can open the pane over a laid-out list. */
    private var paneShows by mutableStateOf<Route?>(null)

    private fun show(
        files: Files = Files(pullUps, dips, plank, breather),
        shown: Route? = null,
    ) {
        paneShows = shown
        val latest =
            LatestFiles(files, CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined).apply { reread() }
        compose.setContent {
            KettleTheme(darkTheme = false) {
                LibraryScreen(
                    latest,
                    reselects,
                    open = { opened += it },
                    shown = paneShows,
                )
            }
        }
    }

    private fun row(name: String) = compose.onNode(hasText(name, substring = true) and isButton)

    private fun search(query: String) = compose.onNode(hasSetTextAction()).performTextInput(query)

    /** As the board draws it: the type, then the target, and no rest between sets, which is the detail's. */
    @Test
    fun `a row's line drops the rest between sets`() {
        show()

        compose.onNodeWithText("de descanso", substring = true).assertDoesNotExist()
    }

    /** Rest is block structure rather than something anyone browses for, so it never lists. */
    @Test
    fun `lists every exercise but rest, its type leading its summary`() {
        show()

        row("Pull-ups").assertExists()
        row("Plank").assertExists()
        row("Breather").assertDoesNotExist()
        compose.onNodeWithText("Reps · 3 × 8–12").assertExists()
        compose.onNodeWithText("Isometria · 3 × 0:30–1:00").assertExists()
    }

    /** Known items in the reader's language, the user's own as written, after the target (#394). */
    @Test
    fun `a tagged row ends its line with its equipment, and an untagged one is as it was`() {
        show(Files(ringDips, plank))

        compose.onNodeWithText("Reps · 3 × 8 · Argolas, Lifting straps").assertExists()
        compose.onNodeWithText("Isometria · 3 × 0:30–1:00").assertExists()
    }

    /** The row that only needs a bench is first in the file, so only the ranking puts Bench Press above it. */
    @Test
    @Config(qualifiers = "en")
    fun `searching lists a name match above an exercise found only by its equipment`() {
        show(Files(splitSquat, plank, benchPress))

        search("bench")

        assertEquals(
            listOf("Bench Press", "Bulgarian Split Squat"),
            rowNames("Bench Press", "Bulgarian Split Squat", "Plank"),
        )
    }

    @Test
    fun `searching finds equipment by its name in the reader's language`() {
        show(Files(splitSquat, plank, benchPress))

        search("banco")

        row("Bulgarian Split Squat").assertExists()
        row("Bench Press").assertExists()
        row("Plank").assertDoesNotExist()
    }

    /**
     * Pull-ups is tagged `pull_up_bar`, shown as "Pull-up bar": in `en`, since the name rule would split
     * the key into words that English display name has, which is the mistake this pins.
     */
    @Test
    @Config(qualifiers = "en")
    fun `searching the raw key finds nothing through equipment`() {
        show(Files(pullUps.copy(equipment = listOf("pull_up_bar")), plank))

        search("pull_up_bar")

        compose.onNodeWithText("Nothing matched").assertExists()
    }

    /** So a row found only by its equipment says why it's listed, and a name match marks the name. */
    @Test
    @Config(qualifiers = "en")
    fun `a search marks what it matched, in the name or in the equipment`() {
        show(Files(splitSquat, benchPress))

        search("bench")

        assertEquals(listOf("Bench"), line("Bench Press", 0).marked())
        assertEquals(emptyList<String>(), line("Bench Press", 1).marked())
        assertEquals(emptyList<String>(), line("Bulgarian Split Squat", 0).marked())
        assertEquals(listOf("Bench"), line("Bulgarian Split Squat", 1).marked())
    }

    @Test
    fun `narrows the list to matching names`() {
        show()

        search("dip")

        row("Dips").assertExists()
        row("Pull-ups").assertDoesNotExist()
    }

    @Test
    fun `quotes the query back when a search matched nothing`() {
        show()

        search("zzz")

        compose.onNodeWithText("Nada encontrado").assertExists()
        compose.onNodeWithText("Nenhum resultado para \"zzz\"", substring = true).assertExists()
    }

    /** Nothing was typed, so there is no query to quote: pointing at the filters is all the card can say. */
    @Test
    fun `points at the filters when a filter emptied the list instead`() {
        show()

        choose("Cardio")

        compose.onNodeWithText("Nada encontrado").assertExists()
        compose.onNodeWithText("Nada aqui se encaixa nesses filtros", substring = true).assertExists()
    }

    /**
     * Named by its own words, which Voice Access matches, with what it's set to as its state, and it says
     * whether its menu is open. It shows the type once one is chosen, so a narrowed list says so.
     */
    @Test
    fun `the Type filter narrows to its type and says which one is on`() {
        show()
        typeFilter()
            .assertHeightIsAtLeast(48.dp)
            .assert(hasText("Tipo"))
            .assert(hasStateDescription("todos os tipos"))
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
        compose.onNode(hasContentDescription("Tipo", substring = true)).assertDoesNotExist()
        typeFilter().performClick()
        typeFilter().assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse))
        menuItem("Todos").assertIsSelected()
        compose.onNode(hasText("Isometria") and isSelectable).performClick()

        typeFilter().assert(hasText("Isometria")).assert(hasStateDescription("Isometria"))
        typeFilter().assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
        row("Plank").assertExists()
        row("Pull-ups").assertDoesNotExist()
        // The count is what the filter left, not the library: it describes the list under it.
        compose.onNode(hasSetTextAction() and hasText("Buscar 1 exercício")).assertExists()
    }

    /** Every type but rest is on the menu, in the order a library tends to hold them. */
    @Test
    fun `offers every type but rest`() {
        show()

        typeFilter().performClick()

        listOf("Todos", "HIIT", "Reps", "Isometria", "EMOM", "AMRAP", "Cardio").forEach { menuItem(it).assertExists() }
        menuItem("Descanso").assertDoesNotExist()
    }

    /** Stored in kilograms always; 60 kg reads as 132.3 lb, at pounds' one decimal. */
    @Test
    fun `shows a target weight in the reader's unit`() {
        show(Files(rows, preferences = imperial))

        compose.onNodeWithText("Reps · 3 × 5 · 132.3 lb").assertExists()
    }

    /** Each type's line, in its own words; the reps and ranged-hold lines are covered above. */
    @Test
    fun `summarises every other type in one line`() {
        val others =
            listOf(
                Exercise("burpees", "Burpees", ExerciseConfig.Hiit(40.0, 20.0, 8)) to
                    "trabalho 0:40 · descanso 0:20 · ×8",
                Exercise("swings", "Swings", ExerciseConfig.Emom(60.0, 10.0)) to "intervalo de 1:00 · 10 min",
                Exercise("cindy", "Cindy", ExerciseConfig.Amrap(600.0)) to "limite de 10:00",
                Exercise("run", "Run", ExerciseConfig.Cardio(distanceMeters = 5000.0)) to "5000 m",
                Exercise("bike", "Bike", ExerciseConfig.Cardio(durationSec = 1200.0)) to "20:00",
                Exercise("hang", "Dead hang", ExerciseConfig.TimedHold(3, restSec = 60.0)) to
                    "3 × isometria máxima",
            )
        show(Files(*others.map { it.first }.toTypedArray()))

        for ((_, line) in others) {
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(line, substring = true))
            compose.onNodeWithText(line, substring = true).assertExists()
        }
    }

    @Test
    fun `shows a target weight in kilograms by default`() {
        show(Files(rows))

        compose.onNodeWithText("Reps · 3 × 5 · 60 kg").assertExists()
    }

    @Test
    fun `a row opens its exercise's detail, which the form is one tap behind`() {
        show()

        row("Dips").assertHeightIsAtLeast(48.dp).performClick()

        assertEquals(listOf(Route(Destination.ExerciseDetail, mapOf("id" to "dips"))), opened)
    }

    @Test
    fun `is translated`() {
        show()

        typeFilter().assert(hasText("Tipo")).assert(hasStateDescription("todos os tipos"))
        // The field is named by its placeholder, read inside the field's own node.
        compose.onNode(hasSetTextAction() and hasText("Buscar 3 exercícios")).assertExists()
    }

    /** #153 dropped re-tap-to-top with RN's bar; each tab's port brings it back for its own list. */
    @Test
    fun `a tap on the Library tab while it shows scrolls back to the top`() {
        val many = (1..30).map { Exercise("e$it", "Exercise $it", ExerciseConfig.Amrap(600.0)) }
        show(Files(*many.toTypedArray()))
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(many.size)
        compose.onNode(hasSetTextAction()).assertDoesNotExist()

        reselects.tryEmit(Tab.Progress)
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()

        reselects.tryEmit(Tab.Library)
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
    }

    /**
     * Where the list was scrolled survives the activity being recreated, and so process death (#683): the
     * list-and-detail layout swaps Library's pane in and out as the window resizes.
     */
    @Test
    fun `the list keeps its scroll through a recreate`() {
        val many = (1..30).map { Exercise("e$it", "Exercise $it", ExerciseConfig.Amrap(600.0)) }
        val latest =
            LatestFiles(
                Files(*many.toTypedArray()),
                CoroutineScope(Dispatchers.Unconfined),
                io = Dispatchers.Unconfined,
            ).apply { reread() }
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            KettleTheme(darkTheme = false) { LibraryScreen(latest, reselects, open = {}) }
        }
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(many.size)
        row("Exercise 30").assertIsDisplayed()

        restoration.emulateSavedInstanceStateRestore()

        row("Exercise 30").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
    }

    /** Beside Library's pane from 840dp (#686), the row whose detail it shows says so, and only that row. */
    @Test
    fun `the row the pane shows is selected, and no other says anything`() {
        show(shown = Route(Destination.ExerciseDetail, mapOf("id" to dips.id)))

        row("Dips").assertIsSelected()
        row("Pull-ups").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Selected))
    }

    /** Widening with a detail open: the pane appears, and the list scrolls to the row it shows. */
    @Test
    fun `the row the pane shows is scrolled into view`() {
        show(Files(*manyMoves(), plank), shown = Route(Destination.ExerciseDetail, mapOf("id" to plank.id)))

        row("Plank").assertIsDisplayed().assertIsSelected()
    }

    /** Widening over a list already laid out at its top: the pane appears, and the list goes to its row. */
    @Test
    fun `the row is scrolled into view when the pane appears over the list`() {
        show(Files(*manyMoves(), plank))
        row("Plank").assertDoesNotExist()

        paneShows = Route(Destination.ExerciseDetail, mapOf("id" to plank.id))

        row("Plank").assertIsDisplayed().assertIsSelected()
    }

    /**
     * A search or a filter moves the open row in the list, and the list stays where the reader is typing:
     * keyed on where the row sat, each keystroke scrolled the field away to it.
     */
    @Test
    fun `filtering with the open row off screen leaves the search and the filter in view`() {
        // Every other move a hold, so filtering on holds moves Plank up the list but leaves it off screen.
        val moves =
            (1..30).map {
                val config = if (it % 2 == 0) plank.config else ExerciseConfig.Reps(3, 8, restSec = 60.0)
                Exercise("move-$it", "Move number $it", config)
            }
        show(Files(*moves.toTypedArray(), plank), shown = Route(Destination.ExerciseDetail, mapOf("id" to plank.id)))
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)

        choose("Isometria")

        compose.onNode(hasSetTextAction()).assertIsDisplayed()
        row("Plank").assertDoesNotExist()
    }

    /** Thirty exercises before the one a test opens, so that one starts off screen. */
    private fun manyMoves() =
        (1..30)
            .map {
                Exercise(
                    "move-$it",
                    "Move number $it",
                    ExerciseConfig.Reps(3, 8, restSec = 60.0),
                )
            }.toTypedArray()

    private fun typeFilter() =
        compose.onNode(isButton and SemanticsMatcher.keyIsDefined(SemanticsProperties.StateDescription))

    private fun menuItem(label: String) = compose.onNode(hasText(label) and isSelectable)

    private fun choose(label: String) {
        typeFilter().performClick()
        menuItem(label).performClick()
    }

    private val isSelectable = SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)

    private val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

    /** The rows' names top to bottom, each from the first line of its button. */
    private fun rowNames(vararg among: String): List<String> =
        compose
            .onAllNodes(isButton)
            .fetchSemanticsNodes()
            .mapNotNull {
                it.config
                    .getOrNull(SemanticsProperties.Text)
                    ?.firstOrNull()
                    ?.text
            }.filter { it in among }

    /** The text of [row]'s line [index] (0 the name, 1 the detail line), with its styles. */
    private fun line(
        row: String,
        index: Int,
    ): AnnotatedString =
        compose
            .onNode(hasText(row) and isButton)
            .fetchSemanticsNode()
            .config[SemanticsProperties.Text][index]

    private fun AnnotatedString.marked(): List<String> = spanStyles.map { text.substring(it.start, it.end) }

    private class Files(
        vararg exercises: Exercise,
        private val library: Library? = Library(1, exercises.toList(), emptyList(), emptyList()),
        private val preferences: Preferences? = null,
    ) : FakeStoredFiles() {
        override fun sessionLog() = SessionLog(emptyList(), emptyList())

        override fun library() = library

        override fun preferences() = preferences
    }
}

private val pullUps = Exercise("pull-ups", "Pull-ups", ExerciseConfig.Reps(3, 8, 12, restSec = 90.0))
private val dips = Exercise("dips", "Dips", ExerciseConfig.Reps(3, 10, restSec = 60.0))
private val plank = Exercise("plank", "Plank", ExerciseConfig.TimedHold(3, 30.0, 60.0, 60.0))
private val breather = Exercise("breather", "Breather", ExerciseConfig.Rest(30.0))
private val rows = Exercise("rows", "Barbell row", ExerciseConfig.Reps(3, 5, targetWeightKg = 60.0, restSec = 120.0))
private val ringDips =
    Exercise(
        "ring-dips",
        "Ring Dips",
        ExerciseConfig.Reps(3, 8, restSec = 60.0),
        equipment = listOf("rings", "Lifting straps"),
    )
private val benchPress =
    Exercise(
        "bench-press",
        "Bench Press",
        ExerciseConfig.Reps(5, 5, restSec = 60.0),
        equipment = listOf("barbell", "bench"),
    )
private val splitSquat =
    Exercise(
        "split-squat",
        "Bulgarian Split Squat",
        ExerciseConfig.Reps(3, 8, restSec = 60.0),
        equipment = listOf("dumbbell", "bench"),
    )
private val imperial = Preferences(UnitSystem.IMPERIAL, ThemePreference.SYSTEM, false, true, null)
