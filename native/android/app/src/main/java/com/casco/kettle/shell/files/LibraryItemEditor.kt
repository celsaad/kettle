package com.casco.kettle.shell.files

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.casco.kettle.domain.Library
import kotlinx.coroutines.CoroutineScope

/**
 * What one kind of library item brings to its [LibraryItemEditor] (#636): its own rules, and nothing of
 * the edit's lifecycle. [T] is the item, [D] its draft, [P] why Save refused it.
 */
internal interface LibraryItemKind<T : Any, D : Any, P : Any> {
    /** The item's saved name, verbatim: what a confirm names it. */
    fun nameOf(item: T): String

    /** The name typed into [draft] so far, untrimmed. */
    fun draftName(draft: D): String

    /** Whether [after] answers [problem], raised against [before]: a retyped name answers a taken one. */
    fun answers(
        problem: P,
        before: D,
        after: D,
    ): Boolean

    /** What Save makes of [draft], against [library] as it is now: the item to write, or why not. */
    fun submit(
        draft: D,
        existing: T?,
        library: Library,
    ): Submitted<T, P>

    /** [latest], read under the library's lock, with [item] in it; [existing] is what the editor opened. */
    fun withItem(
        latest: Library,
        item: T,
        existing: T?,
    ): Library

    /** [latest] without [item]. Nothing checks it's unused: that's [usedBy]'s, first. */
    fun without(
        latest: Library,
        item: T,
    ): Library

    /** The names of what points at [item] in [library], verbatim, which a delete would leave dangling. */
    fun usedBy(
        library: Library,
        item: T,
    ): List<String>
}

/** What a kind's Save made of a draft. */
internal sealed interface Submitted<out T, out P> {
    data class Built<out T>(
        val item: T,
    ) : Submitted<T, Nothing>

    data class Refused<out P>(
        val problem: P,
    ) : Submitted<Nothing, P>
}

/**
 * A draft and why it was refused, the piece of [LibraryItemEditor] a form with no writes of its own uses
 * too (the workout editor's quick-add): a change that [answers] the refusal drops it, and its action with
 * it, since it was about the draft as it was. A retyped name answers a taken one.
 */
internal class ItemDraft<D : Any, P : Any>(
    opened: D,
    private val answers: (problem: P, before: D, after: D) -> Boolean,
) {
    private var drafted by mutableStateOf(opened)

    var draft: D
        get() = drafted
        set(value) {
            if (problem?.let { answers(it, drafted, value) } == true) problem = null
            drafted = value
        }

    /** Why the draft was refused, until a change answers it. A screen's own field can raise or clear one. */
    var problem by mutableStateOf<P?>(null)
}

/** A write the disk refused, and why, which a full disk or a withdrawn permission can be. */
internal data class LibraryItemFailure(
    val action: Action,
    val refusal: LibraryWriteRefusal,
) {
    enum class Action { Save, Delete }
}

/**
 * One edit of a library item (#636), from opening to the write: the lifecycle the exercise and workout
 * editors share, so a fix to it lands once. The screens keep their layout, their own extras (an
 * exercise's equipment field, a workout's pickers) and how they word a refusal; [kind] brings the item's
 * own rules.
 *
 * Save-at-the-end: the draft is this editor's copy, so closing writes nothing, and Save and Delete write
 * the library once, built on it as it is under its lock by then (#610), never as it was when the editor
 * opened. Every write goes through one [EditorWrites] gate (#612), which [writeAside] shares.
 *
 * No Compose types cross its interface: the state is snapshot state, so the screen recomposes on it and
 * a plain JVM test reads it.
 */
internal class LibraryItemEditor<T : Any, D : Any, P : Any>(
    /** The item being edited, or null for a new one: an `id` the library doesn't hold is one too. */
    val existing: T?,
    private val opened: D,
    private val kind: LibraryItemKind<T, D, P>,
    private val files: LatestFiles,
    scope: CoroutineScope,
    /** The close that follows a Save or a Delete that landed. */
    private val close: () -> Unit,
) {
    private val drafting = ItemDraft(opened, kind::answers)

    /** What's typed. A change that answers the refusal drops it ([LibraryItemKind.answers]). */
    var draft: D by drafting::draft

    /** Whether the draft differs from what the editor opened with: a link or the × asks before dropping it. */
    val changed: Boolean get() = draft != opened

    /** What the confirm names: the saved name, else the one typed so far, verbatim; null before either. */
    val name: String? get() = existing?.let(kind::nameOf) ?: kind.draftName(draft).trim().ifEmpty { null }

    /** Why Save refused, until the draft answers it. A screen's own field can raise or clear one too. */
    var problem: P? by drafting::problem

    var failure by mutableStateOf<LibraryItemFailure?>(null)
        private set

    var confirmingDelete by mutableStateOf(false)
        private set

    private val writes = EditorWrites<Unwritten>(scope)

    /** Once a Save or a Delete has landed: the editor is on its way out, and writes nothing more. */
    val closed: Boolean get() = writes.closed

    /**
     * What points at the item, by name, verbatim: Delete is unavailable while there is any, since a delete
     * would leave it dangling. Read from the library as it is now.
     */
    val usedBy: List<String>
        get() = existing?.let { item -> files.library?.let { kind.usedBy(it, item) } }.orEmpty()

    fun save() =
        writes.whenFree {
            failure = null
            val library = files.library ?: return@whenFree
            when (val submitted = kind.submit(draft, existing, library)) {
                is Submitted.Refused -> {
                    problem = submitted.problem
                }

                // Deleted elsewhere while the editor was up, it goes back in with the edit: what was typed is
                // the newer intent, and nothing can point at it, since its delete needed nothing to.
                is Submitted.Built -> {
                    problem = null
                    write(LibraryItemFailure.Action.Save, closes = true, close) { latest ->
                        LibraryChange.Write(kind.withItem(latest, submitted.item, existing), Written.Done)
                    }
                }
            }
        }

    fun askToDelete() {
        confirmingDelete = usedBy.isEmpty()
    }

    fun dismissDelete() {
        confirmingDelete = false
    }

    /**
     * Asks [usedBy] again when it runs, which is after a write already landing, and once more under the
     * library's lock (#610): the library can change while the confirm is up, and whatever started
     * pointing at the item meanwhile would be left pointing at nothing. Still in use there, nothing is
     * written and the editor stays, its Delete saying why from the library the delete was refused against.
     */
    fun delete() {
        confirmingDelete = false
        writes.whenFree {
            val item = existing ?: return@whenFree
            if (usedBy.isNotEmpty()) return@whenFree
            write(LibraryItemFailure.Action.Delete, closes = true, close) { latest ->
                if (kind.usedBy(latest, item).isEmpty()) {
                    LibraryChange.Write(kind.without(latest, item), Written.Done)
                } else {
                    LibraryChange.Keep(Written.InUse)
                }
            }
        }
    }

    /**
     * [change] written now, the editor staying open, then [written]: a workout's quick-added exercise,
     * which goes into the library before the block that uses it. Straight to the gate, not queued behind
     * a write in flight: one tapped while a write lands is dropped, so a second tap can neither write
     * twice nor take the queue's one slot from a Save or a Delete waiting behind it. A refusal shows as a
     * Save's.
     */
    fun writeAside(
        change: (Library) -> Library,
        written: () -> Unit,
    ) = write(LibraryItemFailure.Action.Save, closes = false, written) { LibraryChange.Write(change(it), Written.Done) }

    /**
     * [change] applied to the library as it is now, read under its lock, then [written] once a change that
     * landed has, which [closes] the editor or doesn't. A [LibraryChange.Keep] of [Written.InUse] writes
     * nothing and leaves the editor as it was, the library it was refused against shown.
     */
    private fun write(
        action: LibraryItemFailure.Action,
        closes: Boolean,
        written: () -> Unit,
        change: (Library) -> LibraryChange<Written>,
    ) {
        files.library ?: return
        writes.write(
            closes,
            write = {
                var outcome: Written? = null
                val refused = libraryWriteOrRefusal { outcome = files.changeLibrary(change) }
                when {
                    refused != null -> Unwritten.Refused(LibraryItemFailure(action, refused))
                    outcome == Written.InUse -> Unwritten.InUse
                    else -> null
                }
            },
        ) { unwritten ->
            failure = (unwritten as? Unwritten.Refused)?.failure
            if (unwritten == null) written()
        }
    }

    /** What a write came to: landed, or kept back under the lock by something now pointing at the item. */
    private enum class Written { Done, InUse }

    /** Why a write didn't land: the disk refused it, or something points at the item by then. */
    private sealed interface Unwritten {
        data class Refused(
            val failure: LibraryItemFailure,
        ) : Unwritten

        data object InUse : Unwritten
    }
}
