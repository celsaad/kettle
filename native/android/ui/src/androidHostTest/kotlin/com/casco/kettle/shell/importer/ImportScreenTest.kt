package com.casco.kettle.shell.importer

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.MAX_IMPORT_BYTES
import com.casco.kettle.domain.Program
import com.casco.kettle.domain.ProgramWeek
import com.casco.kettle.domain.SessionLog
import com.casco.kettle.domain.serializeLibraryYaml
import com.casco.kettle.storage.LibraryTooLargeException
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.Locale

/**
 * Import (#244): the sources, refusals, preview and merge.
 * The hand-offs to an assistant are `ImportHandoffTest`'s. Import is the only path outside data takes
 * into the library, so every refusal is asserted to write nothing.
 *
 * The preview's arithmetic and the diff are `:shared`'s (`ImportPreviewTest`, `LibraryDiffTest`).
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-w400dp-h4000dp")
class ImportScreenTest : ImportHarness() {
    // the picker and refusals

    // A cancel is a normal outcome, and reporting it as a failure would train the reader to ignore the
    // error line that matters.
    @Test
    fun `does nothing when the picker is dismissed`() {
        val files = chooseFile()

        assertEquals(1, picks)
        absent(NO_CHANGES)
        shown("Escolher um arquivo")
        files.nothingWritten()
    }

    @Test
    fun `names a file's size to one decimal, half up, with a point in any language`() {
        picked = { FilePick.Picked("exercises.yaml", 1_280, serializeLibraryYaml(current)) }
        show()
        press("Escolher um arquivo")

        compose.onNodeWithText("1.3 KB", substring = true).assertExists()
    }

    @Test
    fun `surfaces a YAML syntax error`() {
        picksText("exercises: [\n  - id: broken")
        val files = chooseFile()

        compose.onNode(hasText("YAML inválido:", substring = true)).assertExists()
        files.nothingWritten()
    }

    // `programs` is missing. It parses as YAML perfectly well, so only the schema stands in the way.
    @Test
    fun `surfaces a schema error rather than importing a partial library`() {
        picksText("version: 1\nexercises: []\nworkouts: []\n")
        val files = chooseFile()

        compose.onNode(hasText("Não corresponde ao formato do exercises.yaml", substring = true)).assertExists()
        compose.onNode(hasText("programs", substring = true)).assertExists()
        files.nothingWritten()
    }

    // The slot rule (#461): a week of two sessions labels both, and the refusal names the week and day.
    @Test
    fun `names the week of a slot with no day label, and imports nothing`() {
        picksText(slotted("[{ week: 1, workout: w }, { week: 2, workout: w }, { week: 2, day: Seg, workout: w }]"))
        val files = chooseFile()

        compose
            .onNode(
                hasText(
                    "O programa \"p\" na semana 2 tem mais de uma sessão, " +
                        "então cada uma precisa do próprio rótulo em day:",
                ),
            ).assertExists()
        files.nothingWritten()
    }

    @Test
    fun `names the week and the day two slots share, and imports nothing`() {
        picksText(slotted("[{ week: 1, day: Seg, workout: w }, { week: 1, day: Seg, workout: w }]"))
        val files = chooseFile()

        compose
            .onNode(
                hasText(
                    "O programa \"p\" na semana 1 tem duas sessões com o dia \"Seg\" — " +
                        "cada sessão de uma semana precisa do próprio rótulo de dia",
                ),
            ).assertExists()
        files.nothingWritten()
    }

    private fun slotted(weeks: String) =
        "version: 1\nexercises: []\nworkouts: [{ id: w, name: W, blocks: [] }]\n" +
            "programs: [{ id: p, name: P, weeks: $weeks }]\n"

    // Each file is valid on its own, and only the combination is broken: the check the schema can't make.
    @Test
    fun `refuses a file whose workout points at an exercise nobody has, leaving the ids untranslated`() {
        picks(Library(1, emptyList(), listOf(legDay), emptyList()))
        val files = chooseFile()

        shown("O treino \"leg-day\" referencia o exercício desconhecido \"squats\"")
        files.nothingWritten()
    }

    @Test
    fun `refuses a program week whose workout nobody has, naming the day verbatim`() {
        val program = Program("base-6", "Base 6", listOf(ProgramWeek.Training(2, "Thursday", "legs")))
        picks(Library(1, emptyList(), emptyList(), listOf(program)))
        val files = chooseFile()

        shown("O programa \"base-6\" na semana 2 (Thursday) referencia o treino desconhecido \"legs\"")
        files.nothingWritten()
    }

    // The platform's message says what went wrong; ours says at which step, and the picker is usable again.
    @Test
    fun `surfaces a read failure instead of failing silently`() {
        picked = { FilePick.Failed("Permission denied") }
        val files = chooseFile()

        shown(READ_FAILED)
        button("Escolher um arquivo").assertIsEnabled()
        files.nothingWritten()
    }

    // An import is parsed on the main thread and, once merged, again at every launch, slowing with the
    // square of a long scalar: past the cap it never reaches the parser, from either source.
    @Test
    fun `refuses a file too large to import, found while reading it`() {
        picked = { FilePick.TooLarge }
        val files = chooseFile()

        shown(TOO_LARGE)
        files.nothingWritten()
    }

    @Test
    fun `refuses a paste too large to import before parsing it`() {
        val files = paste("x".repeat(MAX_IMPORT_BYTES + 1))

        shown(TOO_LARGE)
        files.nothingWritten()
    }

    // Counted in bytes, as a picked file is: in characters, this paste was under the limit.
    @Test
    fun `holds a paste in a three-byte script to the same limit as a file`() {
        val files = paste("あ".repeat(MAX_IMPORT_BYTES / 3 + 1))

        shown(TOO_LARGE)
        files.nothingWritten()
    }

    // where a refusal lands (#289): under the source that produced it. After every source, a paste's
    // refusal sat below three packs, off screen, and Review read as a button that did nothing.

    // First-timer order: packs, file, paste, brief. The brief is what used to sit above the refusal.
    @Test
    fun `shows a paste's refusal under the paste box, not after the other sources`() {
        paste(serializeLibraryYaml(Library(1, emptyList(), listOf(legDay), emptyList())))

        assertEquals(
            listOf("Revisar texto colado", UNKNOWN_SQUATS, SHARE_BRIEF),
            inOrder(SHARE_BRIEF, UNKNOWN_SQUATS, "Revisar texto colado"),
        )
    }

    // Returning order: file, brief, paste, packs.
    @Test
    fun `shows a file's refusal under the file box`() {
        picks(Library(1, emptyList(), listOf(legDay), emptyList()))
        show(Files(log = SessionLog(listOf(unfinished), emptyList())))
        press("Escolher um arquivo")

        assertEquals(
            listOf("Escolher um arquivo", UNKNOWN_SQUATS, SHARE_BRIEF, PACKS_TITLE),
            inOrder(PACKS_TITLE, SHARE_BRIEF, UNKNOWN_SQUATS, "Escolher um arquivo"),
        )
    }

    // A pick that fails never reaches the parser, so it takes its own path to the file's site.
    @Test
    fun `shows a failed pick under the file box`() {
        picked = { FilePick.Failed("Permission denied") }
        show(Files(log = SessionLog(listOf(unfinished), emptyList())))
        press("Escolher um arquivo")

        assertEquals(
            listOf("Escolher um arquivo", READ_FAILED, SHARE_BRIEF),
            inOrder(SHARE_BRIEF, READ_FAILED, "Escolher um arquivo"),
        )
    }

    // The sources are gone once a preview is up, so a write that fails answers the preview's card.
    @Test
    fun `shows a failed write under the preview's source card`() {
        picks(Library(1, listOf(dips), emptyList(), emptyList()), "more.yaml")
        chooseFile(Files().apply { failure = IOException("no space left") })
        merge().performClick()

        assertEquals(
            listOf("more.yaml", SAVE_FAILED, "dips · exercício"),
            inOrder("dips · exercício", SAVE_FAILED, "more.yaml"),
        )
    }

    @Test
    fun `shows a pack's refusal under the pack that was tapped`() {
        show(Files(library = null))
        press("Academia com Barra", substring = true)

        assertEquals(
            listOf("Academia com Barra", NOT_LOADED, "Kettlebell Essencial", "Escolher um arquivo"),
            inOrder("Escolher um arquivo", "Kettlebell Essencial", NOT_LOADED, "Academia com Barra"),
        )
        compose.onAllNodesWithText(NOT_LOADED).assertCountEquals(1)
    }

    // Focus stays on Review, so the refusal has to announce itself. A pane title, as Applied's card: a
    // live region newly composed sends nothing in Compose. Each refusal is a new node, so pressing Review
    // again on the same broken text is a pane appearing again, not a silent no-change.
    @Test
    fun `announces a refusal, and announces it again when the same one comes back`() {
        paste(serializeLibraryYaml(Library(1, emptyList(), listOf(legDay), emptyList())))
        val refusal = compose.onNode(hasText(UNKNOWN_SQUATS) and paneTitled(UNKNOWN_SQUATS))
        val first = refusal.fetchSemanticsNode().id

        press("Revisar texto colado")

        assertNotEquals(first, refusal.fetchSemanticsNode().id)
    }

    // Short enough that the last pack row ends at the bottom edge once scrolled to, so what's drawn under it
    // starts off screen.
    @Test
    @Config(qualifiers = "pt-w400dp-h640dp")
    fun `brings a refusal into view when it lands below the fold`() {
        show(Files(library = null, log = SessionLog(listOf(unfinished), emptyList())))
        button("Kettlebell Essencial", substring = true).performScrollTo().performClick()

        compose.onNodeWithText(NOT_LOADED).assertIsDisplayed()
    }

    @Test
    fun `previews what would change, and only writes once confirmed`() {
        picks(Library(1, listOf(dips), emptyList(), emptyList()), "more.yaml")
        val files = chooseFile()

        shown("more.yaml")
        shown("512 B · selecionado dos Arquivos")
        shown("dips · exercício")
        shown("Novos")
        files.nothingWritten()

        merge().performClick()

        assertEquals(
            listOf("pull-ups", "dips"),
            files.written
                .single()
                .exercises
                .map { it.id },
        )
        // Not closed: the screen stays to say what landed. Done closes it.
        assertEquals(0, closed)
    }

    // A program-only file once previewed as "0 new, 0 updated" and merged its programs regardless.
    @Test
    fun `counts and lists programs, not just exercises and workouts`() {
        picks(Library(1, emptyList(), emptyList(), listOf(base6)))
        val files = chooseFile()

        shown("base-6 · programa")
        shown("Novos")
        // The only non-zero tile.
        compose.onAllNodesWithText("1").assertCountEquals(1)
        absent(NO_CHANGES)

        merge().performClick()

        assertEquals(
            listOf("base-6"),
            files.written
                .single()
                .programs
                .map { it.id },
        )
    }

    @Test
    fun `counts an existing program as an update`() {
        picks(Library(1, emptyList(), emptyList(), listOf(base6.copy(name = "Base 6 v2"))))
        chooseFile(Files(current.copy(programs = listOf(base6))))

        shown("Atualizados")
    }

    @Test
    fun `says so when the file adds and changes nothing`() {
        picks(Library(1, emptyList(), emptyList(), emptyList()))
        chooseFile()

        shown(NO_CHANGES)
    }

    // Merge classifies by id, not by value, so "no changes" is reachable only by an empty file.
    @Test
    fun `counts a re-imported identical file as updates, not as no changes`() {
        picks(current)
        chooseFile()

        absent(NO_CHANGES)
        shown("Atualizados")
    }

    // pasting

    @Test
    fun `previews a pasted library and merges it on confirm`() {
        val files = paste(serializeLibraryYaml(Library(1, listOf(dips), emptyList(), emptyList())))

        shown("YAML colado")
        shown("dips · exercício")
        shown("Novos")
        files.nothingWritten()
        // No file and no I/O on this path at all.
        assertEquals(0, picks)

        merge().performClick()

        assertEquals(
            listOf("pull-ups", "dips"),
            files.written
                .single()
                .exercises
                .map { it.id },
        )
    }

    // Trimmed first, so the label describes the YAML, not the blank lines a chat window appended.
    @Test
    fun `counts the lines it is about to merge`() {
        val yaml = serializeLibraryYaml(Library(1, listOf(dips), emptyList(), emptyList()))
        paste("$yaml\n\n")

        shown("${yaml.trim().split('\n').size} linhas coladas")
    }

    @Test
    fun `refuses malformed YAML the same way the picker does, keeping the text to fix`() {
        val files = paste("exercises: [\n  - id: broken")

        compose.onNode(hasText("YAML inválido:", substring = true)).assertExists()
        files.nothingWritten()
        compose.onNode(hasContentDescription(PASTE_BOX)).assert(hasText("exercises: [\n  - id: broken"))
    }

    @Test
    fun `refuses a merge-level break, which the schema alone would let through`() {
        val files = paste(serializeLibraryYaml(Library(1, emptyList(), listOf(legDay), emptyList())))

        shown("O treino \"leg-day\" referencia o exercício desconhecido \"squats\"")
        files.nothingWritten()
    }

    // No preview and no error: whitespace reaching the parser would come back "the input is empty".
    @Test
    fun `does nothing on an empty box`() {
        paste("   \n  ")

        button("Revisar texto colado").assertIsNotEnabled()
        compose.onAllNodes(hasText("YAML inválido:", substring = true)).assertCountEquals(0)
        absent("YAML colado")
    }

    @Test
    fun `tells TalkBack the paste box opens and closes`() {
        show()

        button("Colar YAML").assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
        press("Colar YAML")
        button("Colar YAML").assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse))
    }

    // A file read in flight would replace a pack's preview when it lands, and Merge would write the file.
    @Test
    fun `holds the other sources while a file is being read`() {
        val never = CompletableDeferred<FilePick>()
        picked = { never.await() }
        show()
        press("Colar YAML")
        compose.onNode(hasContentDescription(PASTE_BOX)).performTextReplacement("version: 1")

        press("Escolher um arquivo")

        button("Firme e Forte", substring = true).assertIsNotEnabled()
        button("Revisar texto colado").assertIsNotEnabled()
    }

    // the update diff

    @Test
    fun `names what an updated exercise is about to lose`() {
        picks(Library(1, listOf(pullUps.copy(config = threeSets.copy(sets = 4))), emptyList(), emptyList()))
        chooseFile()

        compose.onNodeWithContentDescription("Séries: era 3, agora: 4").assertExists()
    }

    // A kilogram figure shown to someone working in pounds describes a change they didn't make.
    @Test
    fun `prints a weight in the reader's own units`() {
        picks(
            Library(1, listOf(pullUps.copy(config = threeSets.copy(targetWeightKg = 65.0))), emptyList(), emptyList()),
        )
        chooseFile(Files(preferences = imperial))

        compose.onNodeWithContentDescription("Peso: era não definido, agora: 143.3 lb").assertExists()
    }

    @Test
    fun `prints a changed rest as a value, not with a field label's suffix`() {
        picks(Library(1, listOf(pullUps.copy(config = threeSets.copy(restSec = 60.0))), emptyList(), emptyList()))
        chooseFile()

        compose.onNodeWithContentDescription("Descanso: era 90 s, agora: 60 s").assertExists()
    }

    // A known item reads in the reader's language; the user's own words stay as they wrote them.
    @Test
    fun `names equipment added, a known item translated and the user's own words verbatim`() {
        val gripped = pullUps.copy(equipment = listOf("Pull-up bar", "fat grips"))
        picks(Library(1, listOf(gripped), emptyList(), emptyList()))
        chooseFile()

        compose
            .onNodeWithContentDescription("Equipamento adicionado: era —, agora: Barra fixa, fat grips")
            .assertExists()
    }

    // An item still listed is never heard as taken away: TalkBack says "removed" of the bench alone.
    // Known by the shipped vocabulary, which only Import hands the preview: without it, these differ.
    @Test
    fun `reads a known item's change of spelling as no change`() {
        val before = current.copy(exercises = listOf(pullUps.copy(equipment = listOf("Pull-up bar"))))
        picks(Library(1, listOf(pullUps.copy(equipment = listOf("pull_up_bar"))), emptyList(), emptyList()))
        chooseFile(Files(library = before))

        compose.onAllNodesWithText(SAME_VALUES).assertCountEquals(1)
    }

    @Test
    fun `speaks a swap as the item that goes and the item that comes`() {
        val before = current.copy(exercises = listOf(pullUps.copy(equipment = listOf("Barbell", "bench"))))
        picks(Library(1, listOf(pullUps.copy(equipment = listOf("Barbell", "rack"))), emptyList(), emptyList()))
        chooseFile(Files(library = before))

        compose.onNodeWithContentDescription("Equipamento removido: era Banco, agora: removido").assertExists()
        compose.onNodeWithContentDescription("Equipamento adicionado: era —, agora: Rack").assertExists()
        compose.onAllNodes(hasContentDescription("Barra", substring = true)).assertCountEquals(0)
    }

    @Test
    fun `says so when an updated id is byte-identical rather than showing a blank indent`() {
        picks(current)
        chooseFile()

        // One per updated row, the exercise and the workout, so every row accounts for itself.
        compose.onAllNodesWithText(SAME_VALUES).assertCountEquals(2)
    }

    // The noun at the end of the row says new or updated, in words: its mark is an icon, which says
    // nothing (TypeIconTest), so the words are the whole of what TalkBack reads.
    @Test
    fun `says in words whether a row is new or updated`() {
        // dips is new to the library, pull-ups already in it.
        picks(Library(1, listOf(pullUps, dips), emptyList(), emptyList()))
        chooseFile()

        // Under a heading each: what's updated, which can take something away, first.
        compose.onNode(hasText("Atualizados") and isHeading()).assertExists()
        compose.onNode(hasText("Novos") and isHeading()).assertExists()
        shown("dips · exercício")
        shown("pull-ups · exercício")
    }

    // a long preview

    @Test
    fun `shows the first few and offers the rest by count`() {
        picks(Library(1, many, emptyList(), emptyList()))
        chooseFile()

        shown("ex-7 · exercício")
        absent("ex-8 · exercício")
        // The whole list's count, not what's hidden: it answers "how long is this".
        shown("Mostrar todas as 30 alterações")
    }

    @Test
    fun `reveals the rest on request, and can be collapsed again`() {
        picks(Library(1, many, emptyList(), emptyList()))
        chooseFile()

        button("Mostrar todas as 30 alterações").assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
        press("Mostrar todas as 30 alterações")
        shown("ex-29 · exercício")

        button("Mostrar menos").assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse))
        press("Mostrar menos")
        absent("ex-29 · exercício")
    }

    // A layout claim a test can't measure, but the structure it rests on: nothing scrolls between Merge
    // and the root, so no length of list can push it out of view.
    @Test
    fun `leaves the actions reachable without scrolling past the list`() {
        picks(Library(1, many, emptyList(), emptyList()))
        chooseFile()

        merge().assertExists()
        compose.onAllNodes(isMerge and hasAnyAncestor(hasScrollAction())).assertCountEquals(0)
        compose.onAllNodes(hasText("ex-0 · exercício") and hasAnyAncestor(hasScrollAction())).assertCountEquals(1)
    }

    @Test
    fun `carries the expansion into what landed, rather than re-collapsing under the reader`() {
        picks(Library(1, many, emptyList(), emptyList()))
        chooseFile()
        press("Mostrar todas as 30 alterações")
        merge().performClick()

        shown("ex-29 · exercício")
    }

    @Test
    fun `offers no toggle when the list is short enough to read`() {
        picks(Library(1, listOf(dips), emptyList(), emptyList()))
        chooseFile()

        compose.onAllNodes(hasText("Mostrar todas", substring = true)).assertCountEquals(0)
    }

    // after a successful merge

    @Test
    fun `reports what landed instead of vanishing`() {
        picks(Library(1, listOf(dips), emptyList(), listOf(base6)))
        chooseFile()
        merge().performClick()

        shown("Importado")
        shown("2 itens novos · 0 atualizados")
        // The ids that landed are still named, so the confirmation is specific.
        shown("dips · exercício")
        shown("base-6 · programa")
    }

    // Focus doesn't move and the result swaps in below it, so nothing re-reads on its own. A pane title,
    // which TalkBack speaks as the card appears: a live region new to the tree sent nothing on a device.
    @Test
    fun `announces the result, which a screen reader would otherwise miss`() {
        picks(Library(1, listOf(dips), emptyList(), emptyList()))
        chooseFile()
        merge().performClick()

        compose
            .onNode(
                hasText("Importado") and
                    SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Importado. 1 novos, 0 atualizados."),
            ).assertExists()
    }

    // Cancel would be a lie now: the library is already on disk.
    @Test
    fun `closes on Done, and offers nothing that implies the import could be undone`() {
        picks(Library(1, listOf(dips), emptyList(), emptyList()))
        chooseFile()
        merge().performClick()

        absent("Cancelar")
        compose.onAllNodes(isMerge and isButton).assertCountEquals(0)
        press("Concluir")

        assertEquals(1, closed)
    }

    // One of each: the case where the two plural fragments have to disagree. "0 atualizados", plural,
    // is pt's `_zero`, which Android's plural rule alone would render singular.
    @Test
    fun `counts an update separately from a new item`() {
        picks(Library(1, listOf(pullUps.copy(name = "Pull-ups (renamed)"), dips), emptyList(), emptyList()))
        chooseFile()
        merge().performClick()

        shown("1 item novo · 1 atualizado")
    }

    @Test
    fun `says why a merge didn't land, and leaves it to try again`() {
        picks(Library(1, listOf(dips), emptyList(), emptyList()))
        val files = chooseFile(Files().apply { failure = IOException("no space left") })

        merge().performClick()

        shown(SAVE_FAILED)
        files.nothingWritten()
        merge().assertIsEnabled()
    }

    // The size refusal's words are ours, not the platform's, so they're translated rather than passed
    // through as an English detail inside the translated frame.
    @Test
    fun `says in the reader's language that the merged library would be too large`() {
        picks(Library(1, listOf(dips), emptyList(), emptyList()))
        val files = chooseFile(Files().apply { failure = LibraryTooLargeException() })

        merge().performClick()

        shown(LIBRARY_TOO_LARGE)
        files.nothingWritten()
    }

    // The failure's slot outlives the preview, so a retry that lands has to take the failure with it,
    // or "couldn't save" stands over the card saying it saved.
    @Test
    fun `drops a failed write's message once a retry lands`() {
        picks(Library(1, listOf(dips), emptyList(), emptyList()))
        val files = chooseFile(Files().apply { failure = IOException("no space left") })
        merge().performClick()
        shown(SAVE_FAILED)

        files.failure = null
        merge().performClick()

        shown("Importado")
        absent(SAVE_FAILED)
    }

    // A second tap while the first write is landing would write twice.
    @Test
    fun `writes once however fast Merge is pressed`() {
        val io = Steps()
        picks(Library(1, listOf(dips), emptyList(), emptyList()))
        val files = show(Files(), io)
        press("Escolher um arquivo")

        merge().performClick()
        merge().assertIsNotEnabled()
        merge().performClick()
        io.run()
        compose.waitForIdle()

        assertEquals(1, files.written.size)
    }

    // the bundled starter packs

    // Three separately pluralised parts: nine and one in one line is what a single count gets wrong.
    @Test
    fun `lists every pack with what it would add`() {
        show()

        shown("Firme e Forte")
        shown("Academia com Barra")
        shown("Kettlebell Essencial")
        shown("9 exercícios · 3 treinos · 1 programa")
    }

    @Test
    fun `previews a pack rather than merging it on the tap`() {
        val files = show()
        press("Firme e Forte", substring = true)

        shown("Pacote inicial que vem com o app")
        merge().assertIsEnabled()
        files.nothingWritten()
    }

    // The id prefixes' whole promise, checked where the reader would see it break.
    @Test
    fun `adds a pack without touching anything already in the library`() {
        val files = show()
        press("Firme e Forte", substring = true)
        merge().performClick()

        shown("13 itens novos · 0 atualizados")
        val merged = files.written.single()
        assertEquals("Pull-ups", merged.exercises.first { it.id == "pull-ups" }.name)
        assertTrue(merged.exercises.any { it.id == "ss-sit-to-stand" })
    }

    // The row follows the language, but what it writes is user data from the moment it lands.
    @Test
    fun `merges the pack in the language being read`() {
        val files = show()
        press("Firme e Forte", substring = true)
        merge().performClick()

        assertEquals(
            "Levantar da Cadeira",
            files.written
                .single()
                .exercises
                .first { it.id == "ss-sit-to-stand" }
                .name,
        )
    }

    // What it writes is the reader's data from the tap on, so a language change after it renames nothing.
    @Test
    fun `freezes the pack in the language it was picked in`() {
        val locale = mutableStateOf(Locale.forLanguageTag("pt"))
        val files = show(locale = locale)
        press("Firme e Forte", substring = true)

        locale.value = Locale.ENGLISH
        compose.waitForIdle()
        merge().performClick()

        assertEquals(
            "Levantar da Cadeira",
            files.written
                .single()
                .exercises
                .first { it.id == "ss-sit-to-stand" }
                .name,
        )
    }

    @Test
    fun `refuses a pack the same way it refuses a file when the library has not loaded`() {
        val files = show(Files(library = null))
        press("Firme e Forte", substring = true)

        shown("A biblioteca ainda não foi carregada.")
        files.nothingWritten()
    }

    // the order of the input sources

    // The packs are the one offer here that costs no file and no typing.
    @Test
    fun `leads with the packs for someone who has logged nothing`() {
        show()

        assertEquals(
            listOf(PACKS_TITLE, "Escolher um arquivo", SHARE_BRIEF),
            inOrder(PACKS_TITLE, "Escolher um arquivo", SHARE_BRIEF),
        )
    }

    // A returning reader came to import a file, and demoting it would trade a real job for a nicety. The
    // brief moves the other way: between the file and the paste, the order of the trip out and back.
    @Test
    fun `leads with the file path once a session has been logged`() {
        show(Files(log = SessionLog(listOf(unfinished), emptyList())))

        assertEquals(
            listOf("Escolher um arquivo", SHARE_BRIEF, "Colar YAML", PACKS_TITLE),
            inOrder(PACKS_TITLE, "Escolher um arquivo", SHARE_BRIEF, "Colar YAML"),
        )
    }

    // RN reads the order once so it can't move under the reader; a log that lands late settles it.
    @Test
    fun `settles the order on the first read of the log`() {
        val io = Steps()
        show(Files(log = SessionLog(listOf(unfinished), emptyList())), io, readFirst = false)

        io.run()
        compose.waitForIdle()

        assertTrue(top("Escolher um arquivo") < top(PACKS_TITLE))
    }

    @Test
    fun `keeps the order when a session lands while the sheet is up`() {
        val files = show()

        files.log = SessionLog(listOf(unfinished), emptyList())
        latest.reread()
        compose.waitForIdle()

        assertTrue(top(PACKS_TITLE) < top("Escolher um arquivo"))
    }

    @Test
    fun `still merges whichever source is picked, whatever the order`() {
        val files = show(Files(log = SessionLog(listOf(unfinished), emptyList())))
        press("Firme e Forte", substring = true)
        merge().performClick()

        assertTrue(
            files.written
                .single()
                .exercises
                .any { it.id.startsWith("ss-") },
        )
    }

    // a11y and i18n

    @Test
    fun `makes every control at least 44dp tall`() {
        picks(Library(1, many, emptyList(), emptyList()))
        show()
        for (label in listOf("Escolher um arquivo", "Colar YAML", "Firme e Forte")) {
            button(label, substring = true).assertHeightIsAtLeast(44.dp)
        }
        press("Colar YAML")
        for (label in listOf(SHARE_BRIEF, COPY_BRIEF, PASTE_FROM_CLIPBOARD)) button(label).assertHeightIsAtLeast(44.dp)
        press("Escolher um arquivo")
        merge().assertHeightIsAtLeast(44.dp)
        for (label in listOf("Cancelar", "Mostrar todas as 30 alterações")) {
            button(label).assertHeightIsAtLeast(44.dp)
        }
    }

    @Test
    fun `renders no untranslated key path`() {
        picks(current)
        show()
        press("Colar YAML")
        compose.onAllNodes(hasTextMatching(KEY_PATH)).assertCountEquals(0)
        press("Escolher um arquivo")
        compose.onAllNodes(hasTextMatching(KEY_PATH)).assertCountEquals(0)
    }
}

private const val UNKNOWN_SQUATS = "O treino \"leg-day\" referencia o exercício desconhecido \"squats\""
private const val NOT_LOADED = "A biblioteca ainda não foi carregada."
private const val READ_FAILED = "Não foi possível ler esse arquivo: Permission denied"
private const val TOO_LARGE = "Grande demais para importar: uma biblioteca pode ter até 512 KB."
private const val LIBRARY_TOO_LARGE =
    "Não salvo: sua biblioteca passaria de 3 MB, grande demais para abrir de novo."
private const val SAVE_FAILED = "Não foi possível salvar sua biblioteca: no space left"

private fun paneTitled(title: String) = SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, title)
