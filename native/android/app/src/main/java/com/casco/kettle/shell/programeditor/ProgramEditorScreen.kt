package com.casco.kettle.shell.programeditor

import android.content.res.Resources
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.ConfigProblem
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.OverrideForm
import com.casco.kettle.domain.Program
import com.casco.kettle.domain.ProgramDraft
import com.casco.kettle.domain.ProgramOverride
import com.casco.kettle.domain.ProgramProblem
import com.casco.kettle.domain.ProgramSubmit
import com.casco.kettle.domain.Reslot
import com.casco.kettle.domain.Slot
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.domain.Workout
import com.casco.kettle.domain.choosingWorkout
import com.casco.kettle.domain.daysOf
import com.casco.kettle.domain.programDraftOf
import com.casco.kettle.domain.removingWeek
import com.casco.kettle.domain.reslotted
import com.casco.kettle.domain.slotMoves
import com.casco.kettle.domain.submitProgram
import com.casco.kettle.domain.togglingRest
import com.casco.kettle.domain.weekNumbers
import com.casco.kettle.domain.withOverrides
import com.casco.kettle.domain.withProgram
import com.casco.kettle.domain.withoutProgram
import com.casco.kettle.shell.R
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.files.LibraryChange
import com.casco.kettle.shell.files.LibraryWriteRefusal
import com.casco.kettle.shell.files.LocalLatestFiles
import com.casco.kettle.shell.files.libraryWriteOrRefusal
import com.casco.kettle.shell.files.text
import com.casco.kettle.shell.files.writeOrRefusal
import com.casco.kettle.shell.form.EditorTitleBar
import com.casco.kettle.shell.form.FieldKind
import com.casco.kettle.shell.form.FieldOptions
import com.casco.kettle.shell.form.FormField
import com.casco.kettle.shell.form.RefusalAction
import com.casco.kettle.shell.form.SheetColumn
import com.casco.kettle.shell.form.dashedBorder
import com.casco.kettle.shell.i18n.deviceUnitSystem
import com.casco.kettle.shell.i18n.pluralText
import com.casco.kettle.shell.list.TextAction
import com.casco.kettle.shell.nav.Destination
import com.casco.kettle.shell.nav.LocalNavigator
import com.casco.kettle.shell.nav.LocalStackEntry
import com.casco.kettle.shell.nav.Route
import com.casco.kettle.shell.nav.Section
import com.casco.kettle.shell.nav.Unsaved
import com.casco.kettle.shell.nav.UnsavedChanges
import com.casco.kettle.shell.nav.rememberCloseThis
import com.casco.kettle.shell.programdetail.PROGRAM_ID_PARAM
import com.casco.kettle.shell.programdetail.isProgramDetailOf
import com.casco.kettle.shell.runner.RunnerHost
import com.casco.kettle.shell.theme.DialogAction
import com.casco.kettle.shell.theme.KettleAlertDialog
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What the route table draws at `Destination.ProgramEditor`, as Program detail and Programs push it:
 * `id` to edit, none to create.
 */
@Composable
fun ProgramEditorRoute(params: Map<String, String>) {
    val navigator = LocalNavigator.current
    val entry = LocalStackEntry.current
    val close = rememberCloseThis()
    val context = LocalContext.current
    val resources = LocalResources.current
    ProgramEditorScreen(
        params["id"],
        LocalLatestFiles.current,
        ProgramEditorActions(
            open = navigator::push,
            close = close,
            // A toast, since the sheet has closed by then and the notice isn't worth stopping anyone for.
            sessionsNotMoved = { count ->
                Toast.makeText(context, resources.sessionsNotMovedText(count), Toast.LENGTH_LONG).show()
            },
            // The editor goes with the Program detail it opened from, which would open on the gone id, and
            // nothing else does (#569): a link that pushed the editor over another editor leaves that one
            // its draft, and a share that arrived over this one since stays where it is. Only when that
            // empties the stack does it land on Programs, as RN's `dismissTo('/programs')` did, rather than
            // on whichever tab was under the sheets.
            deleted = {
                val id = params["id"]
                val left = navigator.entries.filter { it != entry && !it.route.isProgramDetailOf(id) }
                if (entry == null || left.isEmpty()) {
                    navigator.navigate(Route.of(Section.PROGRAMS))
                } else {
                    // Buried first, so the editor's own close, on top, is one back onto what's left.
                    navigator.closeBuried { it.isProgramDetailOf(id) }
                    close()
                }
            },
        ),
    )
}

/** What a Save says when [count] logged sessions couldn't move with their slot (#461). */
internal fun Resources.sessionsNotMovedText(count: Int): String =
    pluralText(R.plurals.programEditor_sessionsNotMoved, R.string.programEditor_sessionsNotMoved_zero, count)

/**
 * What the editor asks of the shell, as parameters so a test hears each one. [deleted] is the close
 * after a delete, past the detail sheet that opened the editor. [sessionsNotMoved] is told how many
 * logged sessions a Save couldn't carry along to their slot's new place, after the sheet has closed.
 * [running] is the session the runner is running, if one, whose file Save leaves to the runner, and
 * [reslotRunning] tells the runner the moves, which it applies to its running session or, during the
 * count-in, to the one it is about to start.
 */
class ProgramEditorActions(
    /** Pushes a route over the editor, which keeps its draft under it: "Open it" on a taken name (#609). */
    val open: (Route) -> Unit,
    val close: () -> Unit,
    val deleted: () -> Unit,
    val sessionsNotMoved: (Int) -> Unit = {},
    val running: () -> String? = { RunnerHost.runningSessionId },
    val reslotRunning: (Reslot) -> Unit = { RunnerHost.session?.reslot(it) },
)

/**
 * A program (#243), as RN's program editor was: its name and its weeks, each a workout or a rest
 * day, with a number, an optional day for a second session in the week, notes, and the per-week
 * overrides. Save-at-the-end: nothing reaches the library until Save, and a refusal writes nothing.
 */
@Composable
fun ProgramEditorScreen(
    id: String?,
    files: LatestFiles,
    actions: ProgramEditorActions,
) {
    val locale = LocalConfiguration.current.locales[0]
    val units = files.preferences?.unitSystem ?: deviceUnitSystem(locale)
    // Nothing before the library is read, so a program that is there is never offered as new.
    val library = files.library ?: return
    val scope = rememberCoroutineScope()
    // Taken from the first read and kept: the shell reads again while the sheet is up, and from then
    // on the draft is the user's.
    val editor = remember(id) { Editor(library.programs.firstOrNull { it.id == id }, files, scope, actions) }
    val outline = remember(editor) { EditorOutline(editor) }
    UnsavedChanges { if (editor.unsaved) Unsaved(editor.name) else null }
    Editing(editor, WeekContext(library, units), outline)
}

/** What every week card reads: the library its workouts and overrides resolve in, and the reader's units. */
internal class WeekContext(
    val library: Library,
    val units: UnitSystem,
) {
    val workouts: List<Workout> get() = library.workouts

    fun workout(id: String) = workouts.firstOrNull { it.id == id }
}

/** A week's overrides panel, when open: choosing what to patch, or the form for one patch. Absent is closed. */
internal sealed interface OverridePanel {
    data object Choosing : OverridePanel

    /** [problem] is the confirm's refusal, cleared by the next keystroke. */
    data class Editing(
        val form: OverrideForm,
        val problem: ConfigProblem? = null,
    ) : OverridePanel
}

/** One edit, from opening to the write: the draft, what is open on each week, and why a write refused. */
internal class Editor(
    /** The program being edited, or null for a new one: an `id` the library doesn't hold is one too. */
    val existing: Program?,
    private val files: LatestFiles,
    private val scope: CoroutineScope,
    private val actions: ProgramEditorActions,
) {
    private val opened = programDraftOf(existing)
    var draft by mutableStateOf(opened)
        private set

    /** Whether the draft differs from what the editor opened with: a link asks before dropping it. */
    val unsaved: Boolean get() = draft != opened

    /** What the confirm names: the saved name, else the one typed so far, verbatim; null before either. */
    val name: String? get() = existing?.name ?: draft.name.trim().ifEmpty { null }
    var problem by mutableStateOf<ProgramProblem?>(null)
        private set
    var failure by mutableStateOf<Failure?>(null)
        private set

    /** Delete's confirm is up. No in-use guard asks first, unlike a workout's: nothing points at a program. */
    var confirmingDelete by mutableStateOf(false)

    /** The week whose workout picker is open, by key: one at a time, as RN had it. */
    var pickerOpen by mutableStateOf<Int?>(null)
        private set

    /**
     * Each week's overrides panel, by week key. Here rather than in the card, so a card scrolled out
     * of the list and back keeps a half-typed override.
     */
    val panels = mutableStateMapOf<Int, OverridePanel>()

    private var writing = false

    /**
     * Set once a write has closed the sheet, and never cleared. RN takes a while to dismiss it, and a
     * tap in between would write again: a second close pops the screen under the sheet, and a Save
     * after a Delete writes the deleted program back.
     */
    private var closed = false

    val close = actions.close

    /**
     * "Open it", while Save is refused for a name another program has (#609): that program's detail,
     * where its Programs row goes, pushed over this editor so the draft stays under it.
     */
    val openTaken: (() -> Unit)?
        get() =
            (problem as? ProgramProblem.NameTaken)?.let { taken ->
                { actions.open(Route(Destination.ProgramDetail, mapOf(PROGRAM_ID_PARAM to taken.existing.id))) }
            }

    /** A new name drops a taken-name refusal, and its action with it: it named the old one. */
    fun edit(change: (ProgramDraft) -> ProgramDraft) {
        val edited = change(draft)
        if (edited.name != draft.name && problem is ProgramProblem.NameTaken) problem = null
        draft = edited
    }

    fun closePicker() {
        pickerOpen = null
    }

    fun removeWeek(key: Int) {
        edit { it.removingWeek(key) }
        panels.remove(key)
        pickerOpen = null
    }

    /** Hides the picker and the overrides with the workout they belong to. */
    fun toggleRest(
        key: Int,
        workouts: List<Workout>,
    ) {
        edit { it.togglingRest(key, workouts) }
        panels.remove(key)
        pickerOpen = null
    }

    fun togglePicker(key: Int) {
        pickerOpen = if (pickerOpen == key) null else key
    }

    /** An open overrides panel goes with the workout it was choosing among. */
    fun chooseWorkout(
        key: Int,
        workoutId: String,
    ) {
        edit { it.choosingWorkout(key, workoutId) }
        panels.remove(key)
        pickerOpen = null
    }

    fun setOverrides(
        key: Int,
        overrides: List<ProgramOverride>,
    ) = edit { it.withOverrides(key, overrides) }

    fun save() {
        if (closed || writing) return
        failure = null
        when (val submitted = submitProgram(draft, existing, files.library?.programs.orEmpty())) {
            is ProgramSubmit.Refused -> {
                problem = submitted.problem
            }

            // Deleted elsewhere while the sheet was up, it goes back in with the edit, as a workout does.
            is ProgramSubmit.Built -> {
                problem = null
                val program = submitted.program
                // Against the program as the sheet opened it. A second editor that saved the same program
                // since is not seen: its moves are already in the log, and these are reckoned from the
                // slots this sheet started with, so a slot both moved goes where this Save says only if
                // its old pair is still the one the log holds. Rare, and named rather than merged.
                val moves = existing?.let { slotMoves(it, draft, program) }.orEmpty()
                write(Failure.Kind.Save, { it.withProgram(program) }) {
                    // The sheet first: a long log is written after it has gone, never while it sits there.
                    close()
                    val failed = carryLog(files, actions, program.id, moves)
                    if (failed > 0) actions.sessionsNotMoved(failed)
                }
            }
        }
    }

    fun delete() {
        confirmingDelete = false
        if (closed) return
        val program = existing ?: return
        write(Failure.Kind.Delete, { it.withoutProgram(program.id) }) { actions.deleted() }
    }

    /**
     * [change] applied to the library as it is now, read under its lock, not as it was when the sheet
     * opened, then [written], which closes the sheet. The library first: a Save's sessions are written
     * after it, by [written]. Not cancelled with the screen once it starts, since a write that lands is
     * shown only by the call that made it, and a Save's sessions follow its program.
     */
    private fun write(
        kind: Failure.Kind,
        change: (Library) -> Library,
        written: suspend () -> Unit,
    ) {
        files.library ?: return
        // A Delete confirmed while a Save is landing, or the reverse: a second write would close twice.
        if (writing) return
        writing = true
        scope.launch {
            withContext(NonCancellable) {
                val refused =
                    libraryWriteOrRefusal { files.changeLibrary { LibraryChange.Write(change(it), Unit) } }
                failure = refused?.let { Failure(kind, it) }
                writing = false
                if (refused == null) {
                    closed = true
                    written()
                }
            }
        }
    }

    data class Failure(
        val kind: Kind,
        val refusal: LibraryWriteRefusal,
    ) {
        enum class Kind { Save, Delete }
    }
}

/**
 * Each logged session of program [programId] moved with its slot (#461), once the program is written,
 * so a slot renumbered, moved or renamed keeps its place in the log, and Today its place in the
 * program; a removed slot's sessions are unplaced, kept in History under the program and placing
 * nothing. Program first, then sessions, and no rollback: a session that fails keeps its old pair, and
 * only the count of those is returned.
 *
 * The runner's session is the runner's to move ([ProgramEditorActions.reslotRunning]): it would write
 * its own copy back over a file written here. A session waiting on the launch's recovery prompt is
 * held in memory too (`FoundRecovery`), and its Finish or Resume writes that copy, so a write here
 * would be lost the same way; that is safe only because `RecoveryPrompt` is modal, so no Save can be
 * made while one waits.
 *
 * Known gaps, named rather than closed: the runner can start, or finish, between [running] being read
 * and the moves reaching it, and a session that ends in that window keeps its old pair; a write the
 * runner fails in moving its session is the runner's to report, not counted here; and the editor
 * reopened and saved again before this carry has finished reckons its moves from the program as now
 * written, so the sessions this one hasn't rewritten yet are missed by the second Save.
 */
private suspend fun carryLog(
    files: LatestFiles,
    actions: ProgramEditorActions,
    programId: String,
    moves: Map<Slot, Slot?>,
): Int {
    if (moves.isEmpty()) return 0
    val running = actions.running()
    // Always told, so a session still counting in starts on the new pair too.
    actions.reslotRunning(Reslot(programId, moves))
    return files.sessionLog
        ?.sessions
        .orEmpty()
        .filter { it.id != running }
        .mapNotNull { it.reslotted(programId, moves) }
        .count { writeOrRefusal { files.writeSession(it) } != null }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Editing(
    editor: Editor,
    context: WeekContext,
    outline: EditorOutline,
) {
    val colors = KettleTheme.colors
    LazyColumn(
        Modifier
            .fillMaxSize()
            .imePadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = Spacing.three, end = Spacing.three, bottom = Spacing.four),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Pinned, as the board draws it: Save stays in reach however far down the weeks go.
        stickyHeader(key = HEADER_KEY) { Column(SheetColumn.background(colors.background)) { TitleBar(editor) } }
        item(key = NAME_KEY) { Column(SheetColumn) { NameAndCount(editor, context) } }
        val numbers = editor.draft.weekNumbers
        numbers.forEachIndexed { index, number ->
            val days = editor.draft.daysOf(number)
            val open = outline.openWeek == number
            item(key = "week-$number") {
                Column(SheetColumn) {
                    WeekRow(number, days, open, WeekPosition(index == 0, index == numbers.lastIndex), outline)
                }
            }
            if (open) {
                itemsIndexed(days, key = { _, day -> day.key }) { n, day ->
                    Column(SheetColumn.padding(start = Spacing.three)) {
                        if (outline.openDay == day.key) {
                            DayEditor(day, DayPlace(n + 1, n == 0, n == days.lastIndex), editor, context, outline)
                        } else {
                            DayRow(day, n + 1, context) { outline.toggleDay(day.key) }
                        }
                    }
                }
                item(key = "week-$number-footer") {
                    Column(
                        SheetColumn.padding(start = Spacing.three),
                    ) { WeekFooter(number, editor, context, outline) }
                }
            }
        }
        item(key = FOOTER_KEY) { Column(SheetColumn) { Footer(editor, context, outline) } }
    }
}

/** "Edit program" and Save, the one place Save is (Cancel is the sheet's ×), and why it refused. */
@Composable
private fun TitleBar(editor: Editor) {
    val title = if (editor.existing == null) R.string.programEditor_newTitle else R.string.programEditor_editTitle
    val openIt = editor.openTaken?.let { RefusalAction(stringResource(R.string.common_openIt), it) }
    EditorTitleBar(stringResource(title), editor::save, refusalText(editor), openIt)
}

/** The name, then "10 weeks · Runs top to bottom", and where to go first with no workouts to pick. */
@Composable
private fun NameAndCount(
    editor: Editor,
    context: WeekContext,
) {
    val colors = KettleTheme.colors
    Text(
        stringResource(R.string.common_name),
        Modifier.padding(bottom = Spacing.one),
        style = KettleType.small,
        color = colors.textSecondary,
    )
    FormField(
        editor.draft.name,
        { name -> editor.edit { it.copy(name = name) } },
        name = stringResource(R.string.common_name),
        placeholder = stringResource(R.string.programEditor_namePlaceholder),
        FieldOptions(kind = FieldKind.Text, fill = colors.backgroundElement),
    )
    Row(Modifier.padding(top = Spacing.three, bottom = Spacing.one), verticalAlignment = Alignment.Bottom) {
        Text(
            pluralText(
                R.plurals.programEditor_weekCount,
                R.string.programEditor_weekCount_zero,
                editor.draft.weekCount,
            ),
            Modifier.weight(1f),
            style = KettleType.heading,
            color = colors.text,
        )
        Text(
            stringResource(R.string.programEditor_runsTopToBottom),
            style = KettleType.small,
            color = colors.textSecondary,
        )
    }
    if (context.workouts.isEmpty()) {
        Text(
            stringResource(R.string.programEditor_noWorkoutsHint),
            Modifier.padding(top = Spacing.one),
            style = KettleType.small,
            color = colors.textSecondary,
        )
    }
}

/** After the weeks: adding one, the program's id and Delete. */
@Composable
private fun Footer(
    editor: Editor,
    context: WeekContext,
    outline: EditorOutline,
) {
    val colors = KettleTheme.colors
    // Every week needs a workout, so with none to pick, adding one could only make a week Save refuses.
    // Disabled, which TalkBack announces, and the hint under the count says where to go instead.
    val canAdd = context.workouts.isNotEmpty()
    Box(
        Modifier
            .padding(top = Spacing.three)
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .dashedBorder(1.5.dp, colors.border, 14.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = canAdd, role = Role.Button) { outline.addWeek(context.workouts) }
            .alpha(if (canAdd) 1f else DISABLED_ALPHA)
            .padding(Spacing.two),
        contentAlignment = Alignment.Center,
    ) {
        Text(stringResource(R.string.programEditor_addWeek), style = KettleType.heading, color = colors.textSecondary)
    }
    val existing = editor.existing ?: return
    Row(Modifier.fillMaxWidth().padding(top = Spacing.three), verticalAlignment = Alignment.CenterVertically) {
        // The id the file keys it by, which a renamed program keeps.
        Text(
            stringResource(R.string.programEditor_id, existing.id),
            Modifier.weight(1f),
            style = KettleType.small.copy(fontFamily = FontFamily.Monospace),
            color = colors.textSecondary,
        )
        TextAction(
            stringResource(R.string.programEditor_deleteProgram),
            KettleType.smallMedium,
            colors.textSecondary,
            onClick = { editor.confirmingDelete = true },
        )
    }
    if (editor.confirmingDelete) {
        KettleAlertDialog(
            title = stringResource(R.string.programEditor_deleteConfirmTitle),
            // The name is the user's, interpolated verbatim.
            body = stringResource(R.string.common_deleteConfirmBody, existing.name),
            onDismissRequest = { editor.confirmingDelete = false },
            confirm = DialogAction(stringResource(R.string.common_delete), editor::delete),
            dismiss = DialogAction(stringResource(R.string.common_cancel)) { editor.confirmingDelete = false },
        )
    }
}

@Composable
private fun refusalText(editor: Editor): String? =
    editor.problem?.let { problemText(it) } ?: editor.failure?.let {
        it.refusal.text(
            if (it.kind == Editor.Failure.Kind.Save) R.string.common_saveFailed else R.string.common_deleteFailed,
        )
    }

@Composable
private fun problemText(problem: ProgramProblem): String =
    when (problem) {
        ProgramProblem.NameRequired -> {
            stringResource(R.string.common_nameRequired)
        }

        ProgramProblem.NoWeeks -> {
            stringResource(R.string.programEditor_addAtLeastOneWeek)
        }

        ProgramProblem.WeekNeedsWorkout -> {
            stringResource(R.string.programEditor_everyWeekNeedsWorkout)
        }

        ProgramProblem.NoTrainingWeek -> {
            stringResource(R.string.programEditor_needsOneWorkoutWeek)
        }

        is ProgramProblem.UnlabelledDay -> {
            stringResource(R.string.programEditor_unlabelledDay, "${problem.week}")
        }

        // RN's label: the number, and the day in brackets when there is one. The day is the user's.
        is ProgramProblem.DuplicateWeek -> {
            stringResource(
                R.string.programEditor_duplicateWeek,
                "${problem.week}" + problem.day?.let { " ($it)" }.orEmpty(),
            )
        }

        ProgramProblem.NoId -> {
            stringResource(R.string.common_couldNotDeriveId)
        }

        is ProgramProblem.NameTaken -> {
            stringResource(R.string.programEditor_nameTaken, problem.existing.name)
        }
    }

internal const val DISABLED_ALPHA = 0.4f

private const val HEADER_KEY = "header"
private const val NAME_KEY = "name"
private const val FOOTER_KEY = "footer"
