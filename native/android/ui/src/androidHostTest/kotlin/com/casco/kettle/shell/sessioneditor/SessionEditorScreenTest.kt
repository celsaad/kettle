package com.casco.kettle.shell.sessioneditor

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.EmomMinuteLog
import com.casco.kettle.domain.Exercise
import com.casco.kettle.domain.ExerciseConfig
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.LoadedDistanceSetLog
import com.casco.kettle.domain.Preferences
import com.casco.kettle.domain.RepsSetLog
import com.casco.kettle.domain.Session
import com.casco.kettle.domain.SessionEntry
import com.casco.kettle.domain.SessionLog
import com.casco.kettle.domain.ThemePreference
import com.casco.kettle.domain.TimedHoldSetLog
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.domain.Workout
import com.casco.kettle.shell.files.FakeStoredFiles
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.theme.KettleTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

/**
 * The session editor (#239), on the harness recipe
 * (#193): in `pt`, since an English assertion passes a hardcoded English string, with the files faked
 * behind [StoredFiles]. Each asserts on the one session written, which is what native's Save does.
 * Also: a write the disk refuses, and the a11y.
 *
 * The arithmetic is `:shared`'s (`SessionEntryFormTest`); these cover the wiring.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt")
class SessionEditorScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var closed = 0

    private lateinit var latest: LatestFiles

    private fun show(files: Files = Files(aSession())) {
        latest =
            LatestFiles(files, CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined).apply { reread() }
        compose.setContent {
            KettleTheme(darkTheme = false) {
                SessionEditorScreen(
                    "session-1",
                    latest,
                    TimeZone.UTC,
                    SessionEditorActions(close = { closed += 1 }),
                )
            }
        }
    }

    /**
     * A value's cell, by the name it announces: the set it's in, then its column, since every row has a
     * "Reps", then the value: "Série 2 · Reps, 8" (#442).
     */
    private fun cell(name: String) = compose.onNode(hasContentDescription(name, substring = true) and isButton)

    /** Taps [name]'s cell, which becomes a field, and types [text] into it. */
    private fun type(
        name: String,
        text: String,
    ) {
        cell(name).performScrollTo().performClick()
        compose.onNode(hasContentDescription(name) and hasSetTextAction()).performTextReplacement(text)
    }

    /** Taps a hold's cell, which opens the time picker, and steps its minutes and seconds before Done. */
    private fun setHold(
        name: String,
        minutes: Int,
        seconds: Int,
    ) {
        cell(name).performScrollTo().performClick()
        val step = { label: String, times: Int ->
            repeat(times) { compose.onNode(hasContentDescription(label) and hasAnyAncestor(isDialog())).performClick() }
        }
        step(if (minutes > 0) "Aumentar Minutos" else "Diminuir Minutos", kotlin.math.abs(minutes))
        step(if (seconds > 0) "Aumentar Segundos" else "Diminuir Segundos", kotlin.math.abs(seconds))
        compose.pressDialogButton("Concluir")
    }

    /** A button by its words or name, scrolled to first, except the pinned Save, which doesn't scroll. */
    private fun press(label: String) =
        compose
            .onNode((hasText(label) or hasContentDescription(label)) and isButton)
            .apply { if (label !in PINNED) performScrollTo() }
            .performClick()

    /** A button inside the dialog, never a same-named one on the screen under it. */
    private fun ComposeContentTestRule.pressDialogButton(label: String) =
        onNode(hasText(label) and hasAnyAncestor(isDialog())).performClick()

    private val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

    // correcting a logged set

    @Test
    fun `writes the edited value back to the entry it came from`() {
        val files = Files(aSession())
        show(files)

        type("Série 2 · Reps", "7")
        press("Salvar")

        val squat =
            squatEntry.copy(
                sets = listOf(squatEntry.sets[0], squatEntry.sets[1].copy(reps = 7)),
            )
        assertEquals(listOf(aSession(listOf(squat, restEntry, plankEntry))), files.written)
        assertEquals(1, closed)
    }

    /**
     * The plank sits at 2 in `session.entries`, where History shows it at 1, having filtered the rest
     * out. Writing by History's position would put this correction on the rest entry.
     */
    @Test
    fun `uses the raw entry index, not the rest-filtered position History shows`() {
        val files = Files(aSession())
        show(files)

        // 0:45 → 1:45 → 1:00
        setHold("Série 1 · Mantido", minutes = 1, seconds = -9)
        press("Salvar")

        assertEquals(
            listOf(squatEntry, restEntry, plankEntry.copy(sets = listOf(TimedHoldSetLog(60.0, 60.0)))),
            files.written.single().entries,
        )
    }

    @Test
    fun `leaves untouched entries alone rather than rewriting them`() {
        val files = Files(aSession())
        show(files)

        type("Série 1 · Reps", "10")
        press("Salvar")

        val entries = files.written.single().entries
        assertEquals(restEntry, entries[1])
        assertEquals(plankEntry, entries[2])
    }

    @Test
    fun `blocks the write and says why when a value is invalid`() {
        val files = Files(aSession())
        show(files)

        type("Série 1 · Esforço", "88")
        press("Salvar")

        compose.onNodeWithText("Back Squat, série 1: Esforço pode ser no máximo 10.").assertExists()
        assertEquals(emptyList<Session>(), files.written)
        assertEquals(0, closed)
    }

    @Test
    fun `converts a load typed in pounds back to kilograms`() {
        val files = Files(aSession(), preferences = imperial)
        show(files)

        type("Série 1 · Carga (lb)", "135")
        press("Salvar")

        val written = files.written.single().entries[0] as SessionEntry.Reps
        assertEquals(61.23, written.sets[0].weightKg)
        // The set left alone keeps its stored kilograms, not the 60.01 a trip through pounds makes.
        assertEquals(60.0, written.sets[1].weightKg)
    }

    // The session editor's one write closes it, so a Save after it has landed writes nothing (#277, #612).
    @Test
    fun `writes and closes once for a Save tapped after the first has landed`() {
        val files = Files(aSession())
        show(files)

        press("Salvar")
        press("Salvar")

        assertEquals(1, files.written.size)
        assertEquals(1, closed)
    }

    // Degrading beats losing the correction: the screen stays open, with the edit, and says why.
    @Test
    fun `stays open and says why when the disk refuses the write`() {
        val files = Files(aSession()).apply { failure = IOException("disk full") }
        show(files)

        type("Série 1 · Reps", "10")
        press("Salvar")

        compose.onNodeWithText("Não foi possível salvar: disk full").assertExists()
        assertEquals(0, closed)
    }

    // A SecurityException often carries no message; the refusal must still show, or Save looks dead.
    @Test
    fun `says the write was refused even when the disk gives no reason`() {
        val files = Files(aSession()).apply { failure = IOException() }
        show(files)

        press("Salvar")

        compose.onNodeWithText("Não foi possível salvar: IOException").assertExists()
        assertEquals(0, closed)
    }

    /**
     * The shell rereads the log while the sheet is up (a native sheet coming up, the app returning to
     * the front). RN's editor copied its drafts once; a reread must not throw away what the user has
     * typed.
     */
    @Test
    fun `keeps what was typed when the log is read again underneath it`() {
        val files = Files(aSession())
        show(files)

        type("Série 2 · Reps", "7")
        files.rewrite(aSession(listOf(squatEntry, restEntry)))
        latest.reread()
        compose.waitForIdle()

        compose.onNode(hasContentDescription("Série 2 · Reps") and hasSetTextAction()).assert(hasText("7"))
    }

    // a value typed down to zero

    @Test
    fun `says the set will go, then drops it on save`() {
        val files = Files(aSession())
        show(files)
        compose.onNodeWithText(ZERO_HINT).assertDoesNotExist()

        type("Série 1 · Reps", "0")
        compose.onNodeWithText(ZERO_HINT).assertExists()
        press("Salvar")

        assertEquals(squatEntry.copy(sets = listOf(squatEntry.sets[1])), files.written.single().entries[0])
    }

    @Test
    fun `removes the exercise when its only set goes to zero`() {
        val files = Files(aSession())
        show(files)

        setHold("Série 1 · Mantido", minutes = 0, seconds = -9)
        press("Salvar")

        assertEquals(listOf(squatEntry, restEntry), files.written.single().entries)
    }

    @Test
    fun `shows an old session without its zero sets, and indexes what it shows`() {
        val skipped = SessionEntry.Reps("back-squat", listOf(RepsSetLog(reps = 0, restTakenSec = 90.0)))
        val files = Files(aSession(listOf(skipped, restEntry, plankEntry)))
        show(files)

        compose.onNodeWithText("Back Squat").assertDoesNotExist()
        setHold("Série 1 · Mantido", minutes = 0, seconds = 1)
        press("Salvar")

        assertEquals(
            listOf(restEntry, plankEntry.copy(sets = listOf(TimedHoldSetLog(50.0, 60.0)))),
            files.written.single().entries,
        )
    }

    // removing

    @Test
    fun `drops one set without confirming, since the entry survives it`() {
        val files = Files(aSession())
        show(files)

        press("Remover série 1 de Back Squat")

        compose.onNode(isDialog()).assertDoesNotExist()
        press("Salvar")
        assertEquals(squatEntry.copy(sets = listOf(squatEntry.sets[1])), files.written.single().entries[0])
    }

    // The last set takes the exercise with it, at once, as agreed on #442: Undo is the way back.
    @Test
    fun `removes an exercise's last set, and the exercise with it, without asking`() {
        val files = Files(aSession())
        show(files)

        press("Remover série 1 de Plank")
        compose.onNode(isDialog()).assertDoesNotExist()
        compose.onNodeWithText("Plank removido").assertExists()
        press("Salvar")

        assertEquals(listOf(squatEntry, restEntry), files.written.single().entries)
    }

    // Undo puts back the set that was there, its rest and stored kilograms too: the session saves unchanged.
    @Test
    fun `puts a removed set back exactly with Undo`() {
        val files = Files(aSession())
        show(files)

        press("Remover série 1 de Back Squat")
        compose.onNodeWithText("Série 1 de Back Squat removida").assertExists()
        press("Desfazer")
        compose.onNodeWithText("Série 1 de Back Squat removida").assertDoesNotExist()
        press("Salvar")

        assertEquals(aSession(), files.written.single())
    }

    // Keyed on the removal, the bar for a second identical one was the first's node again, and TalkBack
    // said nothing: two equal sets removed in a row are two removals (#456).
    @Test
    fun `shows a fresh Undo bar for a second removal identical to the first`() {
        val same = RepsSetLog(reps = 8, weightKg = 60.0, rpe = 8.0, restTakenSec = 90.0)
        show(Files(aSession(listOf(SessionEntry.Reps("back-squat", listOf(same, same, same))))))
        val bar = { compose.onNodeWithText("Série 1 de Back Squat removida").fetchSemanticsNode().id }

        press("Remover série 1 de Back Squat")
        val first = bar()
        press("Remover série 1 de Back Squat")

        assert(bar() != first) { "the second removal reused the first's bar" }
    }

    // a for time's run (#653)

    private val isSwitch = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)

    @Test
    fun `switching Finished on hides the extra reps and saves a finished run without them`() {
        val files = Files(aSession(listOf(SessionEntry.ForTime("fran", false, 2, 600.0, extraReps = 14))))
        show(files)
        cell("fran · Reps extras").assertExists()

        compose.onNode(hasContentDescription("fran · Concluído") and isSwitch).performScrollTo().performClick()
        cell("fran · Reps extras").assertDoesNotExist()
        type("fran · Rodadas", "3")
        press("Salvar")

        assertEquals(listOf(SessionEntry.ForTime("fran", true, 3, 600.0)), files.written.single().entries)
    }

    @Test
    fun `refuses a finished run with no rounds, and says why`() {
        val files = Files(aSession(listOf(SessionEntry.ForTime("fran", true, 3, 582.0))))
        show(files)

        type("fran · Rodadas", "0")
        press("Salvar")

        compose.onNodeWithText("fran: Uma execução concluída precisa de pelo menos 1 rodada.").assertExists()
        assertEquals(emptyList<Session>(), files.written)
    }

    @Test
    fun `picks a run's time to the second`() {
        val files = Files(aSession(listOf(SessionEntry.ForTime("fran", true, 3, 582.0))))
        show(files)

        setHold("fran · Tempo", minutes = 0, seconds = 1)
        press("Salvar")

        assertEquals(
            SessionEntry.ForTime("fran", true, 3, 583.0),
            files.written
                .single()
                .entries
                .single(),
        )
    }

    // a loaded distance's entry (#677)

    private val sledEntry =
        SessionEntry.LoadedDistance(
            "sled",
            50.0,
            listOf(LoadedDistanceSetLog(41.0, 152.0, 90.0), LoadedDistanceSetLog(44.0, 152.0, 0.0)),
        )

    @Test
    fun `corrects a loaded distance's one distance, above its rows`() {
        val files = Files(aSession(listOf(sledEntry)))
        show(files)

        type("sled · Distância (m)", "40")
        press("Salvar")

        assertEquals(listOf(sledEntry.copy(distanceMeters = 40.0)), files.written.single().entries)
    }

    @Test
    fun `picks a loaded-distance set's time to the second`() {
        val files = Files(aSession(listOf(sledEntry)))
        show(files)

        setHold("Série 1 · Tempo", minutes = 0, seconds = 1)
        press("Salvar")

        assertEquals(
            listOf(42.0, 44.0),
            (
                files.written
                    .single()
                    .entries
                    .single() as SessionEntry.LoadedDistance
            ).sets.map { it.durationSec },
        )
    }

    @Test
    fun `refuses a blank distance, and says where`() {
        val files = Files(aSession(listOf(sledEntry)))
        show(files)

        type("sled · Distância (m)", "")
        press("Salvar")

        compose.onNodeWithText("sled: Preencha o campo Distância.").assertExists()
        assertEquals(emptyList<Session>(), files.written)
    }

    // A one-result table has no set to say, so two HIIT tables' "Rounds, 8" were the same to TalkBack.
    @Test
    fun `names a one-result cell by its exercise`() {
        show(Files(aSession(listOf(squatEntry, SessionEntry.Hiit("back-squat", 8)))))

        compose.onAllNodes(hasContentDescription("Back Squat · ", substring = true) and isButton).assertCountEquals(1)
    }

    // A cell names its row by position: left open across an Undo, it would be on the restored set instead.
    @Test
    fun `closes an open cell on Undo, so typing can't land in the restored set`() {
        val files = Files(aSession())
        show(files)

        press("Remover série 1 de Back Squat")
        cell("Série 1 · Reps").performScrollTo().performClick()
        press("Desfazer")

        compose.onNode(hasContentDescription("Série 1 · Reps") and hasSetTextAction()).assertDoesNotExist()
        press("Salvar")
        assertEquals(aSession(), files.written.single())
    }

    // The first cell losing focus to the second mustn't close the second as it opens.
    @Test
    fun `edits two cells one after another`() {
        val files = Files(aSession())
        show(files)

        type("Série 1 · Reps", "10")
        type("Série 2 · Reps", "11")
        press("Salvar")

        val sets = (files.written.single().entries[0] as SessionEntry.Reps).sets
        assertEquals(listOf(10L, 11L), sets.map { it.reps })
    }

    @Test
    fun `adds a set as a copy of the last, its effort blank`() {
        val files = Files(aSession())
        show(files)

        press("Adicionar uma série a Back Squat")
        press("Salvar")

        val sets = (files.written.single().entries[0] as SessionEntry.Reps).sets
        assertEquals(3, sets.size)
        assertEquals(sets[1].copy(rpe = null, restTakenSec = 0.0), sets[2])
    }

    @Test
    fun `shows a rest as a line it can't change`() {
        show()

        compose.onNodeWithText("Descanso · 2:00 feito").performScrollTo().assertExists()
        compose
            .onNodeWithText(
                "Os descansos são registrados pelo cronômetro e não podem ser editados.",
            ).performScrollTo()
            .assertExists()
    }

    // sessions that can't be edited

    /** The runner writes an in-flight session through its own copy, so an edit here would be overwritten. */
    @Test
    fun `refuses one that is still running, and offers no fields`() {
        show(Files(aSession().copy(endedAt = null)))

        compose.onNodeWithText("Esta sessão ainda está em andamento").assertExists()
        compose.onNodeWithText("Salvar").assertDoesNotExist()
    }

    @Test
    fun `says so when the session is gone rather than rendering an empty form`() {
        show(Files())

        compose.onNodeWithText("Sessão não encontrada").assertExists()
        compose.onNodeWithText("Salvar").assertDoesNotExist()
    }

    @Test
    fun `says so when nothing in the session has editable fields`() {
        show(Files(aSession(listOf(restEntry, SessionEntry.Emom("clean", listOf(EmomMinuteLog(3)))))))

        compose.onNodeWithText("Nada para editar").assertExists()
    }

    // an entry the editor can't rewrite

    @Test
    fun `is shown read-only rather than hidden`() {
        val emom = SessionEntry.Emom("clean", listOf(EmomMinuteLog(3), EmomMinuteLog(3)))
        val files = Files(aSession(listOf(squatEntry, emom)))
        show(files)

        compose.onNodeWithText("Registros minuto a minuto não são editáveis aqui.").assertExists()
        compose.onNodeWithText("2 intervalos · 6 repetições").assertExists()
        // Still saveable: the squat is editable, and the EMOM is written back as it was.
        press("Salvar")
        assertEquals(listOf(squatEntry, emom), files.written.single().entries)
    }

    // in Portuguese

    @Test
    fun `translates its chrome and keeps the user's own names verbatim`() {
        show()

        compose.onNode(hasText("Editar sessão") and isHeading()).assertExists()
        // User data is never translated: the workout's and the exercise's names are the YAML's.
        compose.onNodeWithText("Leg day · 29 de jul.").assertExists()
        compose.onNodeWithText("Back Squat").assertExists()
    }

    @Test
    fun `translates a validation failure`() {
        show()

        type("Série 1 · Reps", "")
        press("Salvar")

        // Where, too: with several tables, the field alone left the cell to be hunted for (#456).
        compose.onNodeWithText("Back Squat, série 1: Preencha o campo Reps.").assertExists()
    }

    // a11y

    @Test
    fun `every control is a button at least 44dp tall`() {
        show()

        for (label in listOf(
            "Remover série 1 de Back Squat",
            "Remover série 1 de Plank",
            "Adicionar uma série a Back Squat",
            "Salvar",
        )) {
            compose
                .onNode((hasText(label) or hasContentDescription(label)) and isButton)
                .apply { if (label != "Salvar") performScrollTo() }
                .assertHeightIsAtLeast(44.dp)
        }
        // A value's cell is a control too: the board's underline is what says a tap changes it.
        cell("Série 1 · Reps").assertHeightIsAtLeast(44.dp)
    }

    @Test
    fun `names each field by its set, since every row's labels are alike`() {
        show()

        for (name in listOf("Série 1 · Reps", "Série 2 · Reps", "Série 2 · Carga (kg)", "Série 1 · Mantido")) {
            cell(name).assertExists()
        }
    }

    // The set and the field are put together by the bundle, which in ja reorders and drops the " · " (#272).
    @Test
    @Config(qualifiers = "ja")
    fun `names each field by its set in the order Japanese puts them`() {
        show()

        for (name in listOf("セット2のレップ", "セット2の負荷（kg）", "セット1の保持")) {
            cell(name).assertExists()
        }
        compose.onNode(hasContentDescription("Back Squatのセット1を削除") and isButton).assertExists()
    }

    private class Files(
        vararg sessions: Session,
        private val preferences: Preferences? = null,
    ) : FakeStoredFiles() {
        private val sessions = sessions.toMutableList()
        val written = mutableListOf<Session>()

        /** Thrown by the next write, as a full disk would. */
        var failure: IOException? = null

        override fun sessionLog() = SessionLog(sessions.toList(), emptyList())

        override fun library() = Library(1, listOf(backSquat, plank), listOf(legDay), emptyList())

        override fun preferences() = preferences

        /** RN writing the file behind the editor's back, as `.dev`'s second writer can. */
        fun rewrite(session: Session) = sessions.replaceAll { if (it.id == session.id) session else it }

        override fun writeSession(session: Session) {
            failure?.let { throw it }
            written += session
            sessions.replaceAll { if (it.id == session.id) session else it }
        }
    }

    private companion object {
        /** Pinned outside the scroll: Save above it, Undo below. */
        val PINNED = setOf("Salvar", "Desfazer")

        const val ZERO_HINT = "Séries com 0 são removidas ao salvar."
    }
}

private val backSquat =
    Exercise("back-squat", "Back Squat", ExerciseConfig.Reps(sets = 2, targetRepsMin = 8, restSec = 90.0))
private val plank = Exercise("plank", "Plank", ExerciseConfig.TimedHold(sets = 1, holdSecMax = 45.0, restSec = 60.0))
private val legDay = Workout("leg-day", "Leg day", emptyList())
private val imperial = Preferences(UnitSystem.IMPERIAL, ThemePreference.SYSTEM, false, true, null)

private val squatEntry =
    SessionEntry.Reps(
        "back-squat",
        listOf(
            RepsSetLog(reps = 8, weightKg = 60.0, rpe = 8.0, restTakenSec = 90.0),
            RepsSetLog(reps = 6, weightKg = 60.0, rpe = 9.0, restTakenSec = 120.0),
        ),
    )
private val restEntry = SessionEntry.Rest("rest", 120.0)
private val plankEntry = SessionEntry.TimedHold("plank", listOf(TimedHoldSetLog(45.0, 60.0)))

private fun aSession(entries: List<SessionEntry> = listOf(squatEntry, restEntry, plankEntry)) =
    Session(
        1,
        "session-1",
        "leg-day",
        null,
        null,
        null,
        "2026-07-29T09:00:00.000Z",
        "2026-07-29T10:00:00.000Z",
        entries,
    )
