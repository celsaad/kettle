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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.EquipmentAdd
import com.casco.kettle.domain.Exercise
import com.casco.kettle.domain.ExerciseDraft
import com.casco.kettle.domain.ExerciseProblem
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.domain.addEquipment
import com.casco.kettle.domain.draftOf
import com.casco.kettle.domain.nextChoices
import com.casco.kettle.domain.nextExercise
import com.casco.kettle.domain.ownEquipment
import com.casco.kettle.domain.targetWeightKg
import com.casco.kettle.domain.withDefaults
import com.casco.kettle.shell.art.ExerciseArt
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.files.LibraryItemEditor
import com.casco.kettle.shell.files.LocalLatestFiles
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
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.common_cancel
import com.casco.kettle.ui.res.common_delete
import com.casco.kettle.ui.res.common_deleteConfirmBody
import com.casco.kettle.ui.res.common_openIt
import com.casco.kettle.ui.res.exerciseEditor_deleteConfirmTitle
import com.casco.kettle.ui.res.exerciseEditor_deleteExercise
import com.casco.kettle.ui.res.exerciseEditor_editTitle
import com.casco.kettle.ui.res.exerciseEditor_equipmentAddIt
import com.casco.kettle.ui.res.exerciseEditor_idLabel
import com.casco.kettle.ui.res.exerciseEditor_inUseReason
import com.casco.kettle.ui.res.exerciseEditor_newTitle
import com.casco.kettle.ui.res.format_listSeparator
import kotlinx.coroutines.CoroutineScope
import org.jetbrains.compose.resources.stringResource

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
    UnsavedChanges { if (editor.unsaved) Unsaved(editor.item.name) else null }
    val title = if (editor.existing == null) Res.string.exerciseEditor_newTitle else Res.string.exerciseEditor_editTitle
    Column(Modifier.fillMaxSize().imePadding()) {
        // Save pinned above what scrolls, as the program and workout editors' (#438, #440): the × is the cancel.
        Box(Modifier.fillMaxWidth().padding(horizontal = Spacing.three), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = MaxContentWidth).fillMaxWidth()) {
                EditorTitleBar(stringResource(title), editor.item::save, refusalText(editor), refusalAction(editor))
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

/**
 * One edit, from the first keystroke to the write: the shared lifecycle ([item]), and the equipment
 * field's text, which is this editor's alone.
 */
private class Editor(
    existing: Exercise?,
    /** What the editor shows and reads a weight in: the units it opened in, whatever Settings says since. */
    val units: UnitSystem,
    /** The vocabulary's keys and names in the reader's language: what an equipment add resolves against. */
    val known: Map<String, String>,
    val files: LatestFiles,
    scope: CoroutineScope,
    private val actions: ExerciseEditorActions,
) {
    val item =
        LibraryItemEditor(
            existing,
            // A link to nothing, another type or itself is ignored here as everywhere (#715): shown, it
            // would refuse a Save that never touched it.
            existing?.let { draftOf(it, units).copy(next = nextExercise(it, files.library?.exercises.orEmpty())?.id) }
                ?: ExerciseDraft.New.withDefaults(),
            ExerciseKind(units) { pending },
            files,
            scope,
        ) { if (it.landed) actions.close() }

    val existing: Exercise? get() = item.existing

    /**
     * What's typed in the equipment field (#634). A change to it drops a refusal for text left there, and
     * its action with it, since it named the old text, or the ceiling its "Add it" ran into.
     */
    val equipment =
        EquipmentEntry {
            val problem = item.problem
            if (problem is ExerciseProblem.EquipmentPending || problem is ExerciseProblem.Equipment) item.problem = null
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
                    item.draft.equipment,
                    equipment.typed,
                    known,
                    ownEquipment(known.keys),
                ) !is EquipmentAdd.Unchanged
            }

    /**
     * Whether the draft differs from what the editor opened with, or text is left in the equipment field
     * (#634): a link or the × asks before dropping either.
     */
    val unsaved: Boolean get() = item.changed || pending != null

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
        val context = FieldContext(item.draft, { item.draft = it }, units, null)
        item.problem =
            equipment.add(equipment.typed, context, known, ownEquipment(known.keys))?.let(ExerciseProblem::Equipment)
        // In the bar instead, not twice: under the field as well, TalkBack would read it over again.
        equipment.refused = null
    }

    /** What "Next exercise" offers (#715), read as the library is now and for the type the draft has. */
    fun nextChoices(): List<Exercise> = nextChoices(existing, item.draft.type, files.library?.exercises.orEmpty())

    /** The exercise a taken name belongs to, on its own page (#609), the one its Library row opens. */
    fun openTaken(exercise: Exercise) =
        actions.open(Route(Destination.ExerciseDetail, mapOf(EXERCISE_PARAM to exercise.id)))
}

@Composable
private fun Editing(editor: Editor) {
    val units = editor.units
    val existing = editor.existing
    val previousKg = existing?.config?.targetWeightKg
    val context = FieldContext(editor.item.draft, { editor.item.draft = it }, units, previousKg)
    ExerciseSheetFields(context, typeLocked = existing != null)
    EquipmentField(context, editor.equipment, editor.known, editor.ownEquipment(editor.known.keys))
    // Only for a saved exercise: the bundled set is keyed by id, which a new one doesn't have yet.
    if (existing != null) {
        Box(Modifier.fillMaxWidth().padding(top = Spacing.three), contentAlignment = Alignment.Center) {
            ExerciseArt(existing.id)
        }
    }
    ExerciseNotesField(editor.item.draft, { editor.item.draft = it })
    // Not on every keystroke: the walk is per exercise of the type, and only the type and library change it.
    val choices = remember(editor.item.draft.type, editor.files.library) { editor.nextChoices() }
    NextExerciseField(editor.item.draft, { editor.item.draft = it }, choices)
    existing?.let { IdAndDelete(editor, it) }
}

/**
 * What a refusal offers: "Open it" for a name another exercise has, "Add it" for text left in the
 * equipment field (#634).
 */
@Composable
private fun refusalAction(editor: Editor): RefusalAction? =
    when (val problem = editor.item.problem) {
        is ExerciseProblem.NameTaken -> {
            RefusalAction(stringResource(Res.string.common_openIt)) { editor.openTaken(problem.existing) }
        }

        is ExerciseProblem.EquipmentPending -> {
            RefusalAction(stringResource(Res.string.exerciseEditor_equipmentAddIt)) { editor.addPending() }
        }

        else -> {
            null
        }
    }

@Composable
private fun refusalText(editor: Editor): String? =
    editor.item.problem?.let { exerciseProblemText(it) }
        ?: editor.item.failure?.text()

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
    val usedBy = editor.item.usedBy
    val reason =
        usedBy.takeIf { it.isNotEmpty() }?.let {
            stringResource(
                Res.string.exerciseEditor_inUseReason,
                it.joinToString(stringResource(Res.string.format_listSeparator)),
            )
        }
    ListRowSeparator(Modifier.padding(top = Spacing.four))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(Res.string.exerciseEditor_idLabel, exercise.id),
            Modifier.weight(1f),
            style = KettleType.code,
            color = colors.textSecondary,
        )
        val enabled = usedBy.isEmpty()
        Text(
            stringResource(Res.string.exerciseEditor_deleteExercise),
            Modifier
                .heightIn(min = 48.dp)
                // Disabled rather than refusing after the tap: TalkBack says it's unavailable, and why.
                .clickable(enabled = enabled, role = Role.Button, onClick = editor.item::askToDelete)
                .semantics { reason?.let { stateDescription = it } }
                .padding(horizontal = Spacing.two)
                .wrapContentHeight(Alignment.CenterVertically),
            style = KettleType.smallMedium,
            color = if (enabled) colors.accentText else colors.textSecondary,
        )
    }
    // Seen, but not read a second time: the button's state already says it.
    reason?.let { Text(it, Modifier.clearAndSetSemantics {}, style = KettleType.small, color = colors.textSecondary) }
    if (editor.item.confirmingDelete) {
        KettleAlertDialog(
            title = stringResource(Res.string.exerciseEditor_deleteConfirmTitle),
            body = stringResource(Res.string.common_deleteConfirmBody, exercise.name),
            onDismissRequest = editor.item::dismissDelete,
            confirm = DialogAction(stringResource(Res.string.common_delete), editor.item::delete),
            dismiss = DialogAction(stringResource(Res.string.common_cancel), editor.item::dismissDelete),
        )
    }
}
