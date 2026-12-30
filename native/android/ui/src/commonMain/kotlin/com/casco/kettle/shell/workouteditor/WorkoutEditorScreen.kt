package com.casco.kettle.shell.workouteditor

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.DraftBlock
import com.casco.kettle.domain.Exercise
import com.casco.kettle.domain.ExerciseDraft
import com.casco.kettle.domain.Workout
import com.casco.kettle.domain.WorkoutBlock
import com.casco.kettle.domain.WorkoutProblem
import com.casco.kettle.domain.adding
import com.casco.kettle.domain.addingCircuit
import com.casco.kettle.domain.moving
import com.casco.kettle.domain.movingBy
import com.casco.kettle.domain.removing
import com.casco.kettle.domain.savesSameAs
import com.casco.kettle.domain.withCircuit
import com.casco.kettle.domain.withExercise
import com.casco.kettle.domain.withMember
import com.casco.kettle.domain.withRestLength
import com.casco.kettle.domain.workoutDraftOf
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.files.LibraryItemEditor
import com.casco.kettle.shell.files.LocalLatestFiles
import com.casco.kettle.shell.files.text
import com.casco.kettle.shell.form.EditorTitleBar
import com.casco.kettle.shell.form.FieldKind
import com.casco.kettle.shell.form.FieldOptions
import com.casco.kettle.shell.form.FormField
import com.casco.kettle.shell.form.RefusalAction
import com.casco.kettle.shell.form.SheetColumn
import com.casco.kettle.shell.i18n.deviceUnitSystem
import com.casco.kettle.shell.i18n.readerLocale
import com.casco.kettle.shell.list.AsideHeading
import com.casco.kettle.shell.list.ListRowSeparator
import com.casco.kettle.shell.nav.Destination
import com.casco.kettle.shell.nav.LocalNavigator
import com.casco.kettle.shell.nav.Route
import com.casco.kettle.shell.nav.Unsaved
import com.casco.kettle.shell.nav.UnsavedChanges
import com.casco.kettle.shell.nav.rememberCloseThis
import com.casco.kettle.shell.theme.DialogAction
import com.casco.kettle.shell.theme.KettleAlertDialog
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.common_cancel
import com.casco.kettle.ui.res.common_close
import com.casco.kettle.ui.res.common_couldNotDeriveId
import com.casco.kettle.ui.res.common_delete
import com.casco.kettle.ui.res.common_deleteConfirmBody
import com.casco.kettle.ui.res.common_name
import com.casco.kettle.ui.res.common_nameRequired
import com.casco.kettle.ui.res.common_openIt
import com.casco.kettle.ui.res.format_listSeparator
import com.casco.kettle.ui.res.workoutEditor_addCircuit
import com.casco.kettle.ui.res.workoutEditor_addExercise
import com.casco.kettle.ui.res.workoutEditor_deleteConfirmTitle
import com.casco.kettle.ui.res.workoutEditor_deleteWorkout
import com.casco.kettle.ui.res.workoutEditor_editTitle
import com.casco.kettle.ui.res.workoutEditor_idLabel
import com.casco.kettle.ui.res.workoutEditor_inThisWorkout
import com.casco.kettle.ui.res.workoutEditor_inUseReason
import com.casco.kettle.ui.res.workoutEditor_namePlaceholder
import com.casco.kettle.ui.res.workoutEditor_nameTaken
import com.casco.kettle.ui.res.workoutEditor_newTitle
import com.casco.kettle.ui.res.workoutEditor_restHint
import com.casco.kettle.ui.res.workoutEditor_runsTopToBottom
import kotlinx.coroutines.CoroutineScope
import org.jetbrains.compose.resources.stringResource
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/**
 * What the route table draws at `Destination.WorkoutEditor`, as Home and Library push it: with an `id` to
 * edit, none to create.
 */
@Composable
fun WorkoutEditorRoute(params: Map<String, String>) {
    WorkoutEditorScreen(
        params["id"],
        LocalLatestFiles.current,
        WorkoutEditorActions(close = rememberCloseThis(), open = LocalNavigator.current::openOrReturnTo),
    )
}

/**
 * What the editor asks of the shell, as parameters so a test hears each one. [open] pushes a route over
 * the editor, which keeps its draft under it, or goes back down to one already open
 * (`Navigator.openOrReturnTo`): "Open it" on a taken name (#609).
 */
class WorkoutEditorActions(
    val close: () -> Unit,
    val open: (Route) -> Unit,
)

/**
 * A workout (#242), as RN's workout editor was: its name and its blocks, plain exercises and
 * circuits, in an order set by dragging a block's grip, or by its "Move up" and "Move down" under a
 * screen reader. New exercises can be made from the pickers without leaving the workout.
 *
 * Save-at-the-end, as the exercise editor is, except for a quick-added exercise: that is written to the
 * library at once, as RN's was, so the block that uses it never points at nothing.
 *
 * One `LazyColumn` holds the whole sheet, so it scrolls as one, and only the blocks are reorderable
 * items in it (`docs/research/compose-reorder.md`). The draft reorders live, during the drag, which
 * the library needs; RN's moved on drop.
 */
@Composable
fun WorkoutEditorScreen(
    id: String?,
    files: LatestFiles,
    actions: WorkoutEditorActions,
) {
    val locale = readerLocale()
    val units = files.preferences?.unitSystem ?: deviceUnitSystem(locale)
    // Nothing before the library is read, so a workout that is there is never offered as new.
    val library = files.library ?: return
    val scope = rememberCoroutineScope()
    // Taken from the first read and kept: the shell reads again while the sheet is up, and from then
    // on the draft is the user's.
    val editor = remember(id) { Editor(library.workouts.firstOrNull { it.id == id }, files, scope, actions) }
    UnsavedChanges { if (editor.unsaved) Unsaved(editor.item.name) else null }
    Editing(editor, BlockContext(library.exercises, units))
}

/**
 * One edit, from opening to the write: the shared lifecycle ([item]), and the pickers, which are this
 * editor's alone.
 */
private class Editor(
    existing: Workout?,
    files: LatestFiles,
    scope: CoroutineScope,
    private val actions: WorkoutEditorActions,
) {
    /**
     * Save and Delete wait on its gate: one tapped while the quick-add's write is landing runs once it has,
     * rather than being dropped (#612).
     */
    val item =
        LibraryItemEditor(existing, workoutDraftOf(existing), WorkoutKind, files, scope) {
            if (it.landed) actions.close()
        }

    val existing: Workout? get() = item.existing
    val pickers = Pickers()

    /**
     * Whether the draft differs from what the editor opened with, or the quick-add holds something typed
     * that isn't in the library yet: a back or a link asks before dropping either.
     */
    val unsaved: Boolean
        get() =
            !item.closed &&
                (item.changed || (pickers.quickAdd && !pickers.form.draft.savesSameAs(ExerciseDraft.New)))

    /**
     * "Open it", while Save is refused for a name another workout has (#609): that workout in its editor,
     * which is where its Workouts row goes, pushed over this one so the draft stays under it. Back down to
     * it instead when its editor is already under this one (#569), so no workout has two editors open.
     */
    val openTaken: (() -> Unit)?
        get() =
            (item.problem as? WorkoutProblem.NameTaken)?.let { taken ->
                { actions.open(Route(Destination.WorkoutEditor, mapOf("id" to taken.existing.id))) }
            }

    /** A picked exercise: into the circuit the picker was opened from, or as a block at the end. */
    fun pick(exerciseId: String) {
        val into = pickers.open as? PickerMode.IntoCircuit
        item.draft =
            if (into != null) {
                item.draft.withCircuit(into.key) { it.withMember(exerciseId) }
            } else {
                item.draft.adding(exerciseId)
            }
        pickers.close()
    }

    val pickerActions get() = PickerActions(::pick, ::addCircuit, ::create, ::useExisting)

    /** Builds the circuit and closes its picker, taking the selection with it so the next one starts empty. */
    fun addCircuit() {
        if (pickers.selection.size < 2) return
        item.draft = item.draft.addingCircuit(pickers.selection)
        pickers.close()
    }

    /**
     * A quick-added exercise, written to the library before it goes into the draft: a block on its own
     * closes the picker, as any pick does; a circuit member is selected and the picker stays up for
     * the next. A refused write keeps the form up, its values in it.
     */
    fun create(exercise: Exercise) {
        val mode = pickers.open ?: return
        item.writeAside({ it.withExercise(exercise) }) { quickAdded(mode, exercise.id) }
    }

    /**
     * The exercise a quick-add's taken name belongs to (#609), where the one it would have created would
     * have gone: already in the library, so there is nothing to write.
     */
    fun useExisting(exerciseId: String) {
        if (item.closed) return
        val mode = pickers.open ?: return
        // A circuit member already ticked stays ticked: the toggle would untick it.
        if (mode == PickerMode.Circuit && exerciseId in pickers.selection) {
            pickers.showQuickAdd(false)
        } else {
            quickAdded(mode, exerciseId)
        }
    }

    fun move(
        fromKey: Any,
        toKey: Any,
    ) {
        val from = item.draft.blocks.indexOfFirst { it.key == fromKey }
        val to = item.draft.blocks.indexOfFirst { it.key == toKey }
        if (from >= 0 && to >= 0) item.draft = item.draft.moving(from, to)
    }
}

/** Closes the quick-add and puts [exerciseId] where [mode]'s picker puts a pick. */
private fun Editor.quickAdded(
    mode: PickerMode,
    exerciseId: String,
) {
    pickers.showQuickAdd(false)
    // Exhaustive, so a new mode has to say where its quick-added exercise goes.
    when (mode) {
        PickerMode.Circuit -> pickers.toggleMember(exerciseId)
        PickerMode.Block, is PickerMode.IntoCircuit -> pick(exerciseId)
    }
}

@Composable
private fun Editing(
    editor: Editor,
    context: BlockContext,
) {
    val colors = KettleTheme.colors
    val listState = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(listState) { from, to -> editor.move(from.key, to.key) }
    val blocks = editor.item.draft.blocks
    val title = if (editor.existing == null) Res.string.workoutEditor_newTitle else Res.string.workoutEditor_editTitle
    LazyColumn(
        Modifier
            .fillMaxSize()
            .imePadding()
            .navigationBarsPadding(),
        state = listState,
        contentPadding = PaddingValues(start = Spacing.three, end = Spacing.three, bottom = Spacing.four),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Save pinned at the top, as the program editor's (#438): the × is the cancel.
        stickyHeader(key = HEADER_KEY) {
            Column(SheetColumn.background(colors.background)) {
                val openIt = editor.openTaken?.let { RefusalAction(stringResource(Res.string.common_openIt), it) }
                EditorTitleBar(stringResource(title), editor.item::save, refusalText(editor), openIt)
            }
        }
        item(key = NAME_KEY) { Column(SheetColumn) { NameAndSection(editor) } }
        items(blocks, key = { it.key }) { draft ->
            ReorderableItem(reorder, key = draft.key, modifier = SheetColumn) { dragging ->
                val lift by animateDpAsState(if (dragging) 8.dp else 0.dp, label = "lift")
                // RN's pickup haptic, so a grab that took reads differently from one that missed.
                val haptic = LocalHapticFeedback.current
                val handle =
                    Modifier.draggableHandle(
                        onDragStarted = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                    )
                // A block whose exercise is gone draws nothing, as in RN, but still counts here: it is
                // still in the workout, and in the file Save writes.
                val place =
                    BlockPlace(blocks.indexOf(draft), blocks.size, handle) {
                        editor.item.draft = editor.item.draft.movingBy(draft.key, it)
                    }
                // Filled, so a row lifted over the others hides them rather than showing through.
                Box(Modifier.shadow(lift, RoundedCornerShape(12.dp)).background(colors.background)) {
                    Block(draft, context, place, editor)
                }
            }
        }
        footer(editor, context)
    }
}

/** The name, then "In this workout", with "Runs top to bottom" beside it. */
@Composable
private fun NameAndSection(editor: Editor) {
    val colors = KettleTheme.colors
    Text(
        stringResource(Res.string.common_name),
        Modifier.padding(bottom = Spacing.one),
        style = KettleType.small,
        color = colors.textSecondary,
    )
    FormField(
        editor.item.draft.name,
        { editor.item.draft = editor.item.draft.copy(name = it) },
        name = stringResource(Res.string.common_name),
        placeholder = stringResource(Res.string.workoutEditor_namePlaceholder),
        FieldOptions(kind = FieldKind.Text, fill = colors.backgroundElement),
    )
    AsideHeading(
        stringResource(Res.string.workoutEditor_inThisWorkout),
        stringResource(Res.string.workoutEditor_runsTopToBottom),
        Modifier.padding(top = Spacing.four, bottom = Spacing.one),
    )
}

/** One block: a circuit, or a plain block's row. A block whose exercise is gone draws nothing, as in RN. */
@Composable
private fun Block(
    draft: DraftBlock,
    context: BlockContext,
    place: BlockPlace,
    editor: Editor,
) {
    val key = draft.key
    val remove = { editor.item.draft = editor.item.draft.removing(key) }
    when (val block = draft.block) {
        is WorkoutBlock.Circuit -> {
            val pickers = editor.pickers
            CircuitSection(
                block,
                context,
                place,
                CircuitActions(
                    change = { changed -> editor.item.draft = editor.item.draft.withCircuit(key) { changed } },
                    remove = remove,
                    togglePicker = { pickers.toggle(PickerMode.IntoCircuit(key)) },
                    picking = pickers.isOpen(PickerMode.IntoCircuit(key)),
                ),
            ) { ExercisePicker(pickers, PickerMode.IntoCircuit(key), context, editor.pickerActions) }
        }

        is WorkoutBlock.ExerciseBlock -> {
            val exercise = context.exercise(block.exerciseId) ?: return
            BlockRow(
                exercise,
                block,
                context.units,
                place,
                BlockActions(remove) { seconds, own ->
                    editor.item.draft =
                        editor.item.draft.withRestLength(key, seconds, own)
                },
            )
        }
    }
}

/** Everything after the blocks: the add buttons and their picker, the rest hint, and the id and Delete. */
private fun LazyListScope.footer(
    editor: Editor,
    context: BlockContext,
) = item(key = FOOTER_KEY) {
    val colors = KettleTheme.colors
    Column(SheetColumn) {
        ListRowSeparator()
        Row(Modifier.padding(top = Spacing.three), horizontalArrangement = Arrangement.spacedBy(Spacing.two)) {
            for (mode in listOf(PickerMode.Block, PickerMode.Circuit)) AddButton(editor.pickers, mode)
        }
        val pickers = editor.pickers
        pickers.open?.takeIf { it !is PickerMode.IntoCircuit }?.let { mode ->
            ExercisePicker(pickers, mode, context, editor.pickerActions)
        }
        Text(
            stringResource(Res.string.workoutEditor_restHint),
            Modifier.padding(top = Spacing.two),
            style = KettleType.small,
            color = colors.textSecondary,
        )
        editor.existing?.let { IdAndDelete(editor, it) }
    }
}

/**
 * "+ Add exercise" or "+ Add circuit", reading "Close" while its picker is open. `minHeight`: at half
 * width the label wraps in any language wordier than English, and RN's fixed 48 clipped it.
 */
@Composable
private fun RowScope.AddButton(
    pickers: Pickers,
    mode: PickerMode,
) {
    val colors = KettleTheme.colors
    val open = pickers.isOpen(mode)
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(colors.backgroundElement)
            .border(1.dp, colors.lineStrong, shape)
            .clickable(role = Role.Button) { pickers.toggle(mode) }
            .semantics {
                if (open) {
                    collapse { true.also { pickers.toggle(mode) } }
                } else {
                    expand { true.also { pickers.toggle(mode) } }
                }
            }.padding(Spacing.two),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(
                when {
                    open -> Res.string.common_close
                    mode == PickerMode.Block -> Res.string.workoutEditor_addExercise
                    else -> Res.string.workoutEditor_addCircuit
                },
            ),
            style = KettleType.smallMedium,
            color = colors.text,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * The workout's id, as text, and Delete: unavailable while a program uses the workout, with why under
 * it, rather than a dialog after the tap. The names are the user's, verbatim.
 */
@Composable
private fun IdAndDelete(
    editor: Editor,
    workout: Workout,
) {
    val colors = KettleTheme.colors
    val usedBy = editor.item.usedBy
    ListRowSeparator(Modifier.padding(top = Spacing.four))
    val reason =
        usedBy.takeIf { it.isNotEmpty() }?.let {
            stringResource(
                Res.string.workoutEditor_inUseReason,
                it.joinToString(stringResource(Res.string.format_listSeparator)),
            )
        }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(Res.string.workoutEditor_idLabel, workout.id),
            Modifier.weight(1f),
            style = KettleType.code,
            color = colors.textSecondary,
        )
        val enabled = usedBy.isEmpty()
        Text(
            stringResource(Res.string.workoutEditor_deleteWorkout),
            Modifier
                .heightIn(min = 48.dp)
                // Disabled rather than refusing after the tap: TalkBack says it's unavailable.
                .clickable(enabled = enabled, role = Role.Button, onClick = editor.item::askToDelete)
                // Its reason with it, so TalkBack says why it is unavailable on the button itself.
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
            title = stringResource(Res.string.workoutEditor_deleteConfirmTitle),
            body = stringResource(Res.string.common_deleteConfirmBody, workout.name),
            onDismissRequest = editor.item::dismissDelete,
            confirm = DialogAction(stringResource(Res.string.common_delete), editor.item::delete),
            dismiss = DialogAction(stringResource(Res.string.common_cancel), editor.item::dismissDelete),
        )
    }
}

@Composable
private fun refusalText(editor: Editor): String? =
    when (val problem = editor.item.problem) {
        WorkoutProblem.NameRequired -> stringResource(Res.string.common_nameRequired)
        WorkoutProblem.NoId -> stringResource(Res.string.common_couldNotDeriveId)
        is WorkoutProblem.NameTaken -> stringResource(Res.string.workoutEditor_nameTaken, problem.existing.name)
        null -> null
    } ?: editor.item.failure?.text()

private const val HEADER_KEY = "header"
private const val NAME_KEY = "name"
private const val FOOTER_KEY = "footer"
