package com.casco.kettle.shell.importer

import androidx.compose.material3.Text
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.casco.kettle.domain.Exercise
import com.casco.kettle.domain.ExerciseConfig
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.Preferences
import com.casco.kettle.domain.Program
import com.casco.kettle.domain.ThemePreference
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.domain.Workout
import com.casco.kettle.shell.exerciseeditor.ExerciseEditorRoute
import com.casco.kettle.shell.files.FakeStoredFiles
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.nav.Destination
import com.casco.kettle.shell.nav.Navigator
import com.casco.kettle.shell.nav.Route
import com.casco.kettle.shell.nav.Section
import com.casco.kettle.shell.nav.Tab
import com.casco.kettle.shell.nav.section
import com.casco.kettle.shell.nav.shellRule
import com.casco.kettle.shell.nav.showShell
import com.casco.kettle.shell.nav.standInName
import com.casco.kettle.shell.nav.tabRoute
import com.casco.kettle.shell.programdetail.PROGRAM_ID_PARAM
import com.casco.kettle.shell.programeditor.ProgramEditorRoute
import com.casco.kettle.shell.programeditor.base
import com.casco.kettle.shell.programeditor.dips
import com.casco.kettle.shell.programeditor.pushDay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A share or a `kettle://` link arriving while the exercise editor is open (#569): it opens over the
 * editor, and back finds the editor as it was left, draft, units and open confirm included. The real
 * editor route in the real shell, so what's held is its own `remember`ed form; what arrives over it is a
 * stand-in. In `pt`, as the editor's tests are.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt")
class ShareOverEditorTest {
    @get:Rule
    val compose = shellRule()

    private val navigator = Navigator()
    private val opener = SharedOpener(navigator, SharedLibraryInbox())
    private val files = Files()
    private val latest =
        LatestFiles(files, CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined).apply { reread() }

    private fun showEditor(
        id: String? = null,
        editor: Destination = Destination.ExerciseEditor,
    ) {
        showEditors()
        go { push(Route(editor, listOfNotNull(id?.let { "id" to it }).toMap())) }
    }

    /** The shell with both editors real and everything else a stand-in, on a tab. */
    private fun showEditors() =
        compose.showShell(navigator, latest) { route ->
            when (route.destination) {
                Destination.ExerciseEditor -> ExerciseEditorRoute(route.params)
                Destination.ProgramEditor -> ProgramEditorRoute(route.params)
                else -> Text(standInName(route))
            }
        }

    private fun press(label: String) =
        compose
            .onNode((hasText(label) or hasContentDescription(label)) and isButton)
            .performScrollTo()
            .performClick()

    private fun programLibrary() {
        files.exercises = listOf(pullUps, dips)
        files.workouts = listOf(pushDay)
        files.programs = listOf(base())
        compose.runOnUiThread { latest.reread() }
    }

    private fun typeDraft() = compose.onNode(hasContentDescription(NAME)).performTextReplacement(DRAFT)

    private fun go(move: Navigator.() -> Unit) {
        compose.runOnUiThread { navigator.move() }
        compose.waitForIdle()
    }

    private fun share() = go { opener.open(SharedLibrary.Text("version: 1")) }

    private fun draftShown() = compose.onNode(hasContentDescription(NAME)).assertTextContains(DRAFT)

    private fun editorOutOfReach() = compose.onNode(hasContentDescription(NAME)).assertDoesNotExist()

    private val confirm get() = compose.onNode(isDialog())

    @Test
    fun `a share over the editor opens on top, and back finds the draft`() {
        showEditor()
        typeDraft()
        share()
        assertEquals(Destination.Import, navigator.sheet?.destination)
        compose.onNodeWithText(standInName(navigator.sheet!!)).assertIsDisplayed()
        // Kept, but out of reach while it's covered.
        editorOutOfReach()

        go { back() }

        assertEquals(Destination.ExerciseEditor, navigator.sheet?.destination)
        draftShown()
    }

    /** A pushed screen over a sheet: the editor stays in its frame under it, out of reach. */
    @Test
    fun `a link to a pushed screen over the editor keeps the draft for back`() {
        showEditor()
        typeDraft()
        go { arrive(Route.fromLink("kettle://settings")!!) }
        compose.onNodeWithText("Screen Settings").assertIsDisplayed()
        editorOutOfReach()

        go { back() }

        draftShown()
    }

    /** Settings is exactly what a link puts over the editor, and it switches the units the form is in. */
    @Test
    fun `a units switch while the editor is covered keeps the draft`() {
        showEditor()
        typeDraft()
        go { arrive(Route(Destination.Settings)) }

        files.preferences = preferences(UnitSystem.IMPERIAL)
        compose.runOnUiThread { latest.reread() }
        compose.waitForIdle()
        go { back() }

        draftShown()
    }

    /** Its window would float over the share, live: confirmed there, it deleted and closed the share. */
    @Test
    fun `a share hides an open confirm, and back shows it again`() {
        files.exercises = listOf(pullUps)
        compose.runOnUiThread { latest.reread() }
        showEditor("pull-ups")
        compose
            .onNode(hasText("Excluir exercício") and isButton)
            .performScrollTo()
            .performClick()
        confirm.assertExists()

        share()
        confirm.assertDoesNotExist()

        go { back() }
        confirm.assertExists()
        assertEquals(emptyList<Library>(), files.written)
    }

    /** A menu is a popup window of its own: left open under a share, it floated over the share, live. */
    @Test
    fun `a share hides an open week menu, and back shows it again`() {
        programLibrary()
        showEditor("base", Destination.ProgramEditor)
        press("Ações da semana 1")
        compose.onNodeWithText("Excluir semana").assertExists()

        share()
        compose.onNodeWithText("Excluir semana").assertDoesNotExist()

        go { back() }
        compose.onNodeWithText("Excluir semana").assertExists()
    }

    /** On top, a program's delete still lands on Programs past everything, not back on Program detail. */
    @Test
    // Tall, as the program editor's own tests are: its delete sits past the weeks in a lazy list.
    @Config(qualifiers = "pt-w400dp-h4000dp")
    fun `a program deleted from the editor on top lands on Programs`() {
        programLibrary()
        showEditor("base", Destination.ProgramEditor)
        press("Excluir programa")
        compose.onNode(hasText("Excluir") and hasAnyAncestor(isDialog())).performClick()
        compose.waitForIdle()

        assertTrue(navigator.sheets.isEmpty())
        assertEquals(Tab.Library, navigator.tab)
        assertEquals(Section.PROGRAMS, navigator.tabRoute(Tab.Library).section(Tab.Library))
    }

    /** The common case: Program detail, then Edit, then Delete lands on Programs, not on the gone detail. */
    @Test
    @Config(qualifiers = "pt-w400dp-h4000dp")
    fun `a program deleted from its Program detail's editor lands on Programs`() {
        programLibrary()
        showEditors()
        go { push(Route(Destination.ProgramDetail, mapOf(PROGRAM_ID_PARAM to "base"))) }
        go { push(Route(Destination.ProgramEditor, mapOf("id" to "base"))) }
        deleteProgram()

        assertTrue(navigator.sheets.isEmpty())
        assertEquals(Tab.Library, navigator.tab)
        assertEquals(Section.PROGRAMS, navigator.tabRoute(Tab.Library).section(Tab.Library))
    }

    /** A link put the program editor over a dirty exercise editor (#569): its Delete leaves that draft be. */
    @Test
    @Config(qualifiers = "pt-w400dp-h4000dp")
    fun `a program deleted over the exercise editor leaves its draft`() {
        programLibrary()
        showEditor()
        typeDraft()
        go { arrive(Route.fromLink("kettle://program-editor?id=base")!!) }
        deleteProgram()

        assertEquals(listOf(Destination.ExerciseEditor), navigator.sheets.map { it.destination })
        draftShown()
    }

    /**
     * A link put Program detail over the dirty exercise editor, and Edit pushed the program editor: Delete
     * takes both and leaves the draft. Pins the order: closing the editor first makes Program detail the
     * top, which `closeBuried` never touches, so it stayed on the gone id over the draft.
     */
    @Test
    @Config(qualifiers = "pt-w400dp-h4000dp")
    fun `a program deleted from a linked Program detail's editor leaves the draft under it`() {
        programLibrary()
        showEditor()
        typeDraft()
        go { arrive(Route.fromLink("kettle://program-detail?$PROGRAM_ID_PARAM=base")!!) }
        go { push(Route(Destination.ProgramEditor, mapOf("id" to "base"))) }
        deleteProgram()

        assertEquals(listOf(Destination.ExerciseEditor), navigator.sheets.map { it.destination })
        draftShown()
    }

    private fun deleteProgram() {
        press("Excluir programa")
        compose.onNode(hasText("Excluir") and hasAnyAncestor(isDialog())).performClick()
        compose.waitForIdle()
    }

    /**
     * A share landing between Delete confirmed and the write (#569): the editor is buried when it closes,
     * so it goes on its own, and Program detail goes with it rather than staying under the share on the
     * gone id.
     */
    @Test
    @Config(qualifiers = "pt-w400dp-h4000dp")
    fun `a program deleted under a share takes its Program detail with it`() {
        programLibrary()
        showEditors()
        go { push(Route(Destination.ProgramDetail, mapOf(PROGRAM_ID_PARAM to "base"))) }
        go { push(Route(Destination.ProgramEditor, mapOf("id" to "base"))) }
        files.writing = { opener.open(SharedLibrary.Text("version: 1")) }
        press("Excluir programa")
        compose.onNode(hasText("Excluir") and hasAnyAncestor(isDialog())).performClick()
        compose.waitForIdle()

        assertEquals(listOf(Destination.Import), navigator.sheets.map { it.destination })
        go { back() }
        assertTrue(navigator.sheets.isEmpty())
    }

    private class Files : FakeStoredFiles() {
        var writing: () -> Unit = {}
        var exercises = emptyList<Exercise>()
        var workouts = emptyList<Workout>()
        var programs = emptyList<Program>()
        var preferences: Preferences? = preferences(UnitSystem.METRIC)
        val written = mutableListOf<Library>()

        override fun library() = written.lastOrNull() ?: Library(1, exercises, workouts, programs)

        override fun preferences() = preferences

        override fun writeLibrary(library: Library) {
            writing()
            written += library
        }
    }

    private companion object {
        const val NAME = "Nome"
        const val DRAFT = "Swing com halter"
        val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        val pullUps = Exercise("pull-ups", "Pull-ups", ExerciseConfig.Reps(sets = 3, targetRepsMin = 8, restSec = 90.0))

        fun preferences(units: UnitSystem) = Preferences(units, ThemePreference.SYSTEM, false, true, null)
    }
}
