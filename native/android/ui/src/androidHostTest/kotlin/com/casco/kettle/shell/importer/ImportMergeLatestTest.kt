package com.casco.kettle.shell.importer

import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.Workout
import com.casco.kettle.domain.WorkoutBlock
import com.casco.kettle.domain.serializeLibraryYaml
import com.casco.kettle.shell.files.LibraryChange
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Merge against a library that changed under the preview (#610): Merge merges the incoming library into
 * the library as it is under the lock, not the one Review saw.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-w400dp-h4000dp")
class ImportMergeLatestTest : ImportHarness() {
    /** A library write through the shell's files, as an editor's Save opened over the preview makes. */
    private fun savedElsewhere(change: (Library) -> Library) =
        runBlocking { latest.changeLibrary { LibraryChange.Write(change(it), Unit) } }

    /**
     * The preview stays up under anything a link opens over it (#610): an edit saved there, then Merge,
     * and the edit is still in the file. Merge once wrote the library merged at Review, undoing it.
     */
    @Test
    fun `keeps an edit saved over the preview`() {
        val files = paste(serializeLibraryYaml(Library(1, listOf(dips), emptyList(), emptyList())))
        val renamed = pullUps.copy(name = "Barra fixa")

        savedElsewhere { it.copy(exercises = listOf(renamed)) }
        merge().performClick()

        assertEquals(listOf(renamed, dips), files.written.last().exercises)
    }

    /** An exercise the incoming workout needs, deleted since Review: refused under the preview. */
    @Test
    fun `refuses a merge the library no longer allows, and writes nothing`() {
        val pullDay = Workout("pull-day", "Pull day", listOf(WorkoutBlock.ExerciseBlock("pull-ups")))
        val files = paste(serializeLibraryYaml(Library(1, emptyList(), listOf(pullDay), emptyList())))

        savedElsewhere { Library(1, emptyList(), emptyList(), emptyList()) }
        merge().performClick()

        shown("O treino \"pull-day\" referencia o exercício desconhecido \"pull-ups\"")
        assertEquals(listOf(Library(1, emptyList(), emptyList(), emptyList())), files.written)
        merge().assertExists()
    }

    /** What Applied lists is the merge as made: dips, added since Review, is an update, not new. */
    @Test
    fun `lists what the merge against the latest library did`() {
        val files = paste(serializeLibraryYaml(Library(1, listOf(dips), emptyList(), emptyList())))
        shown("Novos")

        savedElsewhere { it.copy(exercises = it.exercises + dips.copy(name = "Mergulho")) }
        merge().performClick()

        shown("Importado")
        compose.onNodeWithText("1 atualizado", substring = true).assertExists()
        assertEquals(listOf(pullUps, dips), files.written.last().exercises)
    }
}
