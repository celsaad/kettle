package com.casco.kettle.shell.exerciseeditor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.EquipmentAdd
import com.casco.kettle.domain.Exercise
import com.casco.kettle.domain.ExerciseConfig
import com.casco.kettle.domain.ExerciseDraft
import com.casco.kettle.domain.ExerciseProblem
import com.casco.kettle.domain.ExerciseSubmit
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.domain.addEquipment
import com.casco.kettle.domain.draftOf
import com.casco.kettle.domain.ownEquipment
import com.casco.kettle.domain.submitExercise
import com.casco.kettle.domain.withDefaults
import com.casco.kettle.domain.withExercise
import com.casco.kettle.domain.withoutExercise
import com.casco.kettle.domain.workoutsUsing
import com.casco.kettle.shell.R
import com.casco.kettle.shell.art.ExerciseArt
import com.casco.kettle.shell.files.EditorWrites
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.files.LibraryChange
import com.casco.kettle.shell.files.LibraryWriteRefusal
import com.casco.kettle.shell.files.LocalLatestFiles
import com.casco.kettle.shell.files.libraryWriteOrRefusal
import com.casco.kettle.shell.files.text
import com.casco.kettle.shell.form.EditorTitleBar
import com.casco.kettle.shell.form.RefusalAction
import com.casco.kettle.shell.i18n.deviceUnitSystem
import com.casco.kettle.shell.i18n.knownEquipmentNames
import com.casco.kettle.shell.library.EXERCISE_PARAM
import com.casco.kettle.shell.list.ListRowSeparator
import com.casco.kettle.shell.nav.Destination
import com.casco.kettle.shell.nav.LocalNavigator
import com.casco.kettle.shell.nav.Navigator
import com.casco.kettle.shell.nav.Route
import com.casco.kettle.shell.nav.Unsaved
import com.casco.kettle.shell.nav.UnsavedChanges
import com.casco.kettle.shell.nav.rememberCloseThis
import com.casco.kettle.shell.theme.DialogAction
import com.casco.kettle.shell.theme.KettleAlertDialog
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.MaxContentWidth
import com.casco.kettle.shell.theme.Spacing
import kotlinx.coroutines.CoroutineScope

/**
 * What the route table draws at `Destination.ExerciseEditor`, as Library pushes it: with an `id` to edit,
 * none to create.
 */
@Composable
fun ExerciseEditorRoute(params: Map<String, String>) {
    ExerciseEditorScreen(
        params["id"],
        LocalLatestFiles.current,
        ExerciseEditorActions(close = rememberCloseThis(), open = openOrReturnToExercise(LocalNavigator.current)),
    )
}

/**
 * "Open it" to an exercise's detail through [navigator]: back down to its detail or to its editor, the
 * one higher on the stack, when either is open, so the editor's draft over its detail stays (#569).
 */
private fun openOrReturnToExercise(navigator: Navigator): (Route) -> Unit =
    { detail ->
        val id = detail.params.getValue(EXERCISE_PARAM)
        navigator.openOrReturnTo(detail, editor = Route(Destination.ExerciseEditor, mapOf("id" to id)))
    }

/**
 * What the editor asks of the shell, as parameters so a test hears each one. [open] pushes a route over
 * the editor, which keeps its draft under it, or goes back down to one already open
 * (`Navigator.openOrReturnTo`): "Open it" on a taken name (#609).
 */
class ExerciseEditorActions(
    val close: () -> Unit,
    val open: (Route) -> Unit,
)

/**
 * An exercise's plan (#241), as RN's exercise editor was, now the empty stub at this path: its
 * name, type, config and notes, and the bundled drawing of a seeded one. What the log holds of it is
 * Exercise detail's since #413, which the form is one tap behind. One of the library's writers, all
 * native from the library flip (#245).
 *
 * Save-at-the-end: the form is this screen's copy, so closing writes nothing, and Save writes the
 * whole library once, with this exercise in it, as it is on disk by then.
 */
@Composable
fun ExerciseEditorScreen(
    id: String?,
    files: LatestFiles,
    actions: ExerciseEditorActions,
) {
    val locale = LocalConfiguration.current.locales[0]
    val units = files.preferences?.unitSystem ?: deviceUnitSystem(locale)
    val library = files.library
    val scope = rememberCoroutineScope()
    // Nothing before the library is read, so an exercise that is there is never offered as new.
    if (library == null) return
    // Taken from the first read and kept, as RN's form copied the exercise once: the shell reads again
    // while the sheet is up, and from then on what's typed is the user's. In the units it opened in, kept
    // with it (#569): the weight is never shown in one unit and converted back in the other, and a units
    // switch in Settings, pushed over the editor by a link, doesn't throw the draft away.
    val known = knownEquipmentNames()
    val editor =
        remember(id) { Editor(library.exercises.firstOrNull { it.id == id }, units, known, files, scope, actions) }
    UnsavedChanges { if (editor.unsaved) Unsaved(editor.name) else null }
    val title = if (editor.existing == null) R.string.exerciseEditor_newTitle else R.string.exerciseEditor_editTitle
    Column(Modifier.fillMaxSize().imePadding()) {
        // Save pinned above what scrolls, as the program and workout editors' (#438, #440): the × is the cancel.
        Box(Modifier.fillMaxWidth().padding(horizontal = Spacing.three), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = MaxContentWidth).fillMaxWidth()) {
                EditorTitleBar(stringResource(title), editor::save, refusalText(editor), refusalAction(editor))
            }
        }
        Box(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                Modifier
                    .widthIn(max = MaxContentWidth)
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.three)
                    .padding(bottom = Spacing.four)
                    .navigationBarsPadding(),
            ) {
                Editing(editor)
            }
        }
    }
}

/** One edit, from the first keystroke to the write: the form, and why Save or Delete refused. */
private class Editor(
    /** The exercise being edited, or null for a new one: an `id` the library doesn't hold is one too. */
    val existing: Exercise?,
    /** What the editor shows and reads a weight in: the units it opened in, whatever Settings says since. */
    val units: UnitSystem,
    /** The vocabulary's keys and names in the reader's language: what an equipment add resolves against. */
    val known: Map<String, String>,
    private val files: LatestFiles,
    scope: CoroutineScope,
    private val actions: ExerciseEditorActions,
) {
    private val opened = existing?.let { draftOf(it, units) } ?: ExerciseDraft.New.withDefaults()
    private var drafted by mutableStateOf(opened)

    /** What's typed. A new name drops a taken-name refusal, and its action with it: it named the old one. */
    var draft: ExerciseDraft
        get() = drafted
        set(value) {
            if (value.name != drafted.name && problem is ExerciseProblem.NameTaken) problem = null
            // A ceiling an "Add it" ran into was about the list as it was: an item removed answers it.
            if (value.equipment != drafted.equipment && problem is ExerciseProblem.Equipment) problem = null
            drafted = value
        }

    /**
     * What's typed in the equipment field (#634). A change to it drops a refusal for text left there, and
     * its action with it, since it named the old text, or the ceiling its "Add it" ran into.
     */
    val equipment =
        EquipmentEntry {
            if (problem is ExerciseProblem.EquipmentPending || problem is ExerciseProblem.Equipment) problem = null
        }

    /**
     * The text left in the equipment field that Save would lose (#634), trimmed: only what an add would
     * change the list with, added or refused. Blank text, or an item already listed, which Done would
     * just clear, is nothing lost; the field stays optional.
     */
    val pending: String?
        get() =
            equipment.typed.trim().takeIf {
                addEquipment(
                    draft.equipment,
                    equipment.typed,
                    known,
                    ownEquipment(known.keys),
                ) !is EquipmentAdd.Unchanged
            }

    /**
     * Whether the draft differs from what the editor opened with, or text is left in the equipment field
     * (#634): a link or the × asks before dropping either.
     */
    val unsaved: Boolean get() = draft != opened || pending != null

    /** What the confirm names: the saved name, else the one typed so far, verbatim; null before either. */
    val name: String? get() = existing?.name ?: draft.name.trim().ifEmpty { null }
    var problem by mutableStateOf<ExerciseProblem?>(null)
        private set
    var failure by mutableStateOf<Failure?>(null)
        private set
    var confirmingDelete by mutableStateOf(false)
        private set
    private val writes = EditorWrites<Unwritten>(scope)

    /**
     * The user's own equipment on the library's other exercises (#395), read as the library is now: what
     * the field suggests besides the vocabulary ([known]'s keys).
     */
    fun ownEquipment(known: Set<String>): List<String> =
        files.library
            ?.let { library ->
                ownEquipment(library.copy(exercises = library.exercises.filter { it.id != existing?.id }), known)
            }.orEmpty()

    /**
     * Save's "Add it" (#634): the text left in the field added as Done adds it, and the refusal gone; if
     * the add is refused, a 21st item or one too long, that refusal shows in its place.
     */
    fun addPending() {
        val context = FieldContext(draft, { draft = it }, units, null)
        problem =
            equipment.add(equipment.typed, context, known, ownEquipment(known.keys))?.let(ExerciseProblem::Equipment)
        // In the bar instead, not twice: under the field as well, TalkBack would read it over again.
        equipment.refused = null
    }

    /** The exercise a taken name belongs to, on its own page (#609), the one its Library row opens. */
    fun openTaken(exercise: Exercise) =
        actions.open(Route(Destination.ExerciseDetail, mapOf(EXERCISE_PARAM to exercise.id)))

    fun save() =
        writes.whenFree {
            failure = null
            val exercises = files.library?.exercises.orEmpty()
            val pending = pending
            when (val submitted = submitExercise(draft, existing, units, exercises)) {
                is ExerciseSubmit.Refused -> {
                    problem = submitted.problem
                }

                // Text left in the equipment field would be lost without a word (#634): asked after the
                // draft's own problems, so a blank name still says what's missing first.
                is ExerciseSubmit.Built if pending != null -> {
                    problem = ExerciseProblem.EquipmentPending(pending)
                }

                // Deleted elsewhere while the sheet was up, it goes back in with the edit: what was typed is
                // the newer intent, and nothing can point at it, since its delete needed no workout to use it.
                is ExerciseSubmit.Built -> {
                    problem = null
                    write(Failure.Kind.Save) { latest ->
                        val exercise = submitted.exercise.keepingLoadOf(existing, latest)
                        LibraryChange.Write(latest.withExercise(exercise), Written.Done)
                    }
                }
            }
        }

    /**
     * The workouts using this exercise, plain or in a circuit, by name, verbatim: Delete is unavailable
     * while there are any, since a delete would orphan them. Read from the library as it is now.
     */
    val usedBy: List<String>
        get() =
            existing
                ?.let { exercise ->
                    files.library?.let { workoutsUsing(it, exercise.id) }
                }.orEmpty()
                .map { it.name }

    fun askToDelete() {
        confirmingDelete = usedBy.isEmpty()
    }

    fun dismissDelete() {
        confirmingDelete = false
    }

    /**
     * Asks [usedBy] again, and once more under the library's lock (#610): the library can change while
     * the confirm is up, and a workout that started using the exercise meanwhile would be left pointing
     * at nothing. Still in use there, nothing is written and the sheet stays, the Delete row saying why.
     */
    fun delete() {
        confirmingDelete = false
        writes.whenFree {
            val exercise = existing ?: return@whenFree
            val change = { latest: Library ->
                if (workoutsUsing(latest, exercise.id).isEmpty()) {
                    LibraryChange.Write(latest.withoutExercise(exercise.id), Written.Done)
                } else {
                    LibraryChange.Keep(Written.InUse)
                }
            }
            if (usedBy.isEmpty()) write(Failure.Kind.Delete, change)
        }
    }

    /** What a write came to: landed, or kept back by a workout using the exercise under the lock. */
    private enum class Written { Done, InUse }

    /** Why a write didn't close the sheet: the disk refused it, or a workout uses the exercise by then. */
    private sealed interface Unwritten {
        data class Refused(
            val failure: Failure,
        ) : Unwritten

        data object InUse : Unwritten
    }

    /**
     * [change] applied to the library as it is now, read under its lock, not as it was when the sheet
     * opened: the library can change meanwhile, and a write from the opening copy would undo whatever
     * landed since. Through [writes], which closes the sheet once it lands.
     */
    private fun write(
        kind: Failure.Kind,
        change: (Library) -> LibraryChange<Written>,
    ) {
        files.library ?: return
        writes.write(
            closes = true,
            write = {
                var written: Written? = null
                val refused = libraryWriteOrRefusal { written = files.changeLibrary(change) }
                when {
                    refused != null -> Unwritten.Refused(Failure(kind, refused))
                    written == Written.InUse -> Unwritten.InUse
                    else -> null
                }
            },
        ) { unwritten ->
            failure = (unwritten as? Unwritten.Refused)?.failure
            if (unwritten == null) actions.close()
        }
    }

    /** A write the disk refused, and why, which a full disk or a withdrawn permission can be. */
    data class Failure(
        val kind: Kind,
        val refusal: LibraryWriteRefusal,
    ) {
        enum class Kind { Save, Delete }
    }
}

@Composable
private fun Editing(editor: Editor) {
    val units = editor.units
    val existing = editor.existing
    val previousKg = (existing?.config as? ExerciseConfig.Reps)?.targetWeightKg
    val context = FieldContext(editor.draft, { editor.draft = it }, units, previousKg)
    ExerciseSheetFields(context, typeLocked = existing != null)
    EquipmentField(context, editor.equipment, editor.known, editor.ownEquipment(editor.known.keys))
    // Only for a saved exercise: the bundled set is keyed by id, which a new one doesn't have yet.
    if (existing != null) {
        Box(Modifier.fillMaxWidth().padding(top = Spacing.three), contentAlignment = Alignment.Center) {
            ExerciseArt(existing.id)
        }
    }
    ExerciseNotesField(editor.draft, { editor.draft = it })
    existing?.let { IdAndDelete(editor, it) }
}

/**
 * What a refusal offers: "Open it" for a name another exercise has, "Add it" for text left in the
 * equipment field (#634).
 */
@Composable
private fun refusalAction(editor: Editor): RefusalAction? =
    when (val problem = editor.problem) {
        is ExerciseProblem.NameTaken -> {
            RefusalAction(stringResource(R.string.common_openIt)) { editor.openTaken(problem.existing) }
        }

        is ExerciseProblem.EquipmentPending -> {
            RefusalAction(stringResource(R.string.exerciseEditor_equipmentAddIt)) { editor.addPending() }
        }

        else -> {
            null
        }
    }

@Composable
private fun refusalText(editor: Editor): String? =
    editor.problem?.let { exerciseProblemText(it) }
        ?: editor.failure?.let {
            it.refusal.text(
                if (it.kind ==
                    Editor.Failure.Kind.Save
                ) {
                    R.string.common_saveFailed
                } else {
                    R.string.common_deleteFailed
                },
            )
        }

/**
 * The exercise's id, as text, and Delete: unavailable while a workout uses the exercise, with why on
 * the button's state and under it, as the workout editor's (#440). The names are the user's, verbatim.
 */
@Composable
private fun IdAndDelete(
    editor: Editor,
    exercise: Exercise,
) {
    val colors = KettleTheme.colors
    val usedBy = editor.usedBy
    val reason =
        usedBy.takeIf { it.isNotEmpty() }?.let {
            stringResource(
                R.string.exerciseEditor_inUseReason,
                it.joinToString(stringResource(R.string.format_listSeparator)),
            )
        }
    ListRowSeparator(Modifier.padding(top = Spacing.four))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.exerciseEditor_idLabel, exercise.id),
            Modifier.weight(1f),
            style = KettleType.code,
            color = colors.textSecondary,
        )
        val enabled = usedBy.isEmpty()
        Text(
            stringResource(R.string.exerciseEditor_deleteExercise),
            Modifier
                .heightIn(min = 48.dp)
                // Disabled rather than refusing after the tap: TalkBack says it's unavailable, and why.
                .clickable(enabled = enabled, role = Role.Button, onClick = editor::askToDelete)
                .semantics { reason?.let { stateDescription = it } }
                .padding(horizontal = Spacing.two)
                .wrapContentHeight(Alignment.CenterVertically),
            style = KettleType.smallMedium,
            color = if (enabled) colors.accentText else colors.textSecondary,
        )
    }
    // Seen, but not read a second time: the button's state already says it.
    reason?.let { Text(it, Modifier.clearAndSetSemantics {}, style = KettleType.small, color = colors.textSecondary) }
    if (editor.confirmingDelete) {
        KettleAlertDialog(
            title = stringResource(R.string.exerciseEditor_deleteConfirmTitle),
            body = stringResource(R.string.common_deleteConfirmBody, exercise.name),
            onDismissRequest = editor::dismissDelete,
            confirm = DialogAction(stringResource(R.string.common_delete), editor::delete),
            dismiss = DialogAction(stringResource(R.string.common_cancel), editor::dismissDelete),
        )
    }
}

/**
 * This exercise as saved, with the target load [latest] holds where the form left the load as it
 * opened ([opened]'s): an adopt that landed while the sheet was up (#610) is kept, rather than the
 * opening load written back over it. A load typed in the form is the user's, and wins. Untouched, the
 * form gives back the opening kilograms exactly (`previousWeightKg`), so the comparison is exact.
 */
private fun Exercise.keepingLoadOf(
    opened: Exercise?,
    latest: Library,
): Exercise {
    val saved = config as? ExerciseConfig.Reps
    val openedKg = (opened?.config as? ExerciseConfig.Reps)?.targetWeightKg
    val latestKg = (latest.exercises.firstOrNull { it.id == id }?.config as? ExerciseConfig.Reps)?.targetWeightKg
    val untouched = saved != null && opened != null && saved.targetWeightKg == openedKg
    return if (untouched && latestKg != null) copy(config = saved.copy(targetWeightKg = latestKg)) else this
}
