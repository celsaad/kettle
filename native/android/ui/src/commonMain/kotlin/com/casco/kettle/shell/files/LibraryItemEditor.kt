package com.casco.kettle.shell.files

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.casco.kettle.domain.Library
import kotlinx.coroutines.CoroutineScope

/**
 * What a draft's refusal answers to, beyond the name: [ItemDraft] clears a taken name itself once the name
 * typed changes, and asks [answers] only for a kind's other rules. [D] is the draft, [P] why Save refused it.
 */
interface DraftRules<D : Any, P : Any> {
    /** The name typed into [draft] so far, untrimmed. */
    fun draftName(draft: D): String

    /** Whether [problem] is a name already taken, which any change to the name answers. */
    fun isNameTaken(problem: P): Boolean

    /** Whether [after] answers [problem], raised against [before], by one of the kind's own rules. */
    fun answers(
        problem: P,
        before: D,
        after: D,
    ): Boolean = false
}

/**
 * What one kind of library item brings to its [LibraryItemEditor] (#636): its own rules, and nothing of
 * the edit's lifecycle. [T] is the item.
 */
interface LibraryItemKind<T : Any, D : Any, P : Any> : DraftRules<D, P> {
    /** The item's saved name, verbatim: what a confirm names it. */
    fun nameOf(item: T): String

    /** Whether Save would write the same for both drafts, which leaves a close nothing to lose. */
    fun same(
        draft: D,
        other: D,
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
sealed interface Submitted<out T, out P> {
    data class Built<out T>(
        val item: T,
    ) : Submitted<T, Nothing>

    data class Refused<out P>(
        val problem: P,
    ) : Submitted<Nothing, P>
}

/**
 * A draft and why it was refused, the piece of [LibraryItemEditor] a form with no writes of its own uses
 * too (the workout editor's quick-add): a change that answers the refusal drops it, and its action with
 * it, since it was about the draft as it was. A retyped name answers a taken one, for every kind.
 */
class ItemDraft<D : Any, P : Any>(
    opened: D,
    private val rules: DraftRules<D, P>,
) {
    private var drafted by mutableStateOf(opened)

    var draft: D
        get() = drafted
        set(value) {
            if (problem?.let { answered(it, drafted, value) } == true) problem = null
            drafted = value
        }

    private fun answered(
        problem: P,
        before: D,
        after: D,
    ) = (rules.isNameTaken(problem) && rules.draftName(after) != rules.draftName(before)) ||
        rules.answers(problem, before, after)

    /** Why the draft was refused, until a change answers it. A screen's own field can raise or clear one. */
    var problem by mutableStateOf<P?>(null)
}

/** What came of a Save or a Delete, as [LibraryItemEditor] reports it to its screen. [T] is the item, [D] its draft. */
sealed interface LibraryItemOutcome<out T, out D> {
    /** Whether the write landed, which ends the edit: the screen closes. */
    val landed: Boolean get() = this is Saved<*, *> || this is Deleted

    /**
     * [item] written, as Save built it from [draft]: what follows a save of the kind's own (a program's log
     * carry) reckons from these, not from the draft on screen, which a tap can change while the write lands.
     */
    data class Saved<out T, out D>(
        val item: T,
        val draft: D,
    ) : LibraryItemOutcome<T, D>

    data object Deleted : LibraryItemOutcome<Nothing, Nothing>

    /** Why a write didn't land, and never a landed outcome: what [EditorWrites] carries back. */
    sealed interface Unwritten : LibraryItemOutcome<Nothing, Nothing>

    /** The delete found something pointing at the item by the time it ran, and wrote nothing. */
    data object InUse : Unwritten

    /** The disk refused the write, which a full disk or a withdrawn permission can. */
    data class Refused(
        val action: Action,
        val refusal: LibraryWriteRefusal,
    ) : Unwritten

    enum class Action { Save, Delete }
}

/**
 * One edit of a library item (#636), from opening to the write: the lifecycle the exercise, workout and
 * program editors share, so a fix to it lands once. The screens keep their layout, their own extras (an
 * exercise's equipment field, a workout's pickers, a program's log carry after a save) and how they word
 * a refusal; [kind] brings the item's own rules. What came of each Save and Delete goes to [reported],
 * once.
 *
 * Save-at-the-end: the draft is this editor's copy, so closing writes nothing, and Save and Delete write
 * the library once, built on it as it is under its lock by then (#610), never as it was when the editor
 * opened. Every write goes through one [EditorWrites] gate (#612), which [writeAside] shares.
 *
 * No Compose types cross its interface: the state is snapshot state, so the screen recomposes on it and
 * a plain JVM test reads it.
 */
class LibraryItemEditor<T : Any, D : Any, P : Any>(
    /** The item being edited, or null for a new one: an `id` the library doesn't hold is one too. */
    val existing: T?,
    private val opened: D,
    private val kind: LibraryItemKind<T, D, P>,
    private val files: LatestFiles,
    scope: CoroutineScope,
    /**
     * Every Save's and Delete's outcome, once it's known: the screen closes on [LibraryItemOutcome.Saved]
     * and [LibraryItemOutcome.Deleted], and runs whatever follows a save of its own kind. Suspending, and
     * run inside the write's NonCancellable span ([EditorWrites.write]), so that follow-up isn't cut off
     * by the close it makes.
     */
    private val reported: suspend (LibraryItemOutcome<T, D>) -> Unit,
) {
    private val drafting = ItemDraft(opened, kind)

    /** What's typed. A change that answers the refusal drops it ([ItemDraft]). */
    var draft: D by drafting::draft

    /**
     * Whether Save would write something else than what the editor opened with: a back or a link asks before
     * dropping it. The kind's [LibraryItemKind.same] says, so a change taken back doesn't ask.
     */
    val changed: Boolean get() = !kind.same(draft, opened)

    /** What the confirm names: the saved name, else the one typed so far, verbatim; null before either. */
    val name: String? get() = existing?.let(kind::nameOf) ?: kind.draftName(draft).trim().ifEmpty { null }

    /** Why Save refused, until the draft answers it. A screen's own field can raise or clear one too. */
    var problem: P? by drafting::problem

    /** The last write the disk refused, until the next Save or Delete starts. */
    var failure by mutableStateOf<LibraryItemOutcome.Refused?>(null)
        private set

    var confirmingDelete by mutableStateOf(false)
        private set

    private val writes = EditorWrites<LibraryItemOutcome.Unwritten>(scope)

    /**
     * Once a Save or a Delete has landed: the editor is on its way out, writes nothing more, and has nothing
     * left to lose. It can still be up, its close dropped under a runner that opened meanwhile.
     */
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
            val submitting = draft
            when (val submitted = kind.submit(submitting, existing, library)) {
                is Submitted.Refused -> {
                    problem = submitted.problem
                }

                // Deleted elsewhere while the editor was up, it goes back in with the edit: what was typed is
                // the newer intent, and nothing can point at it, since its delete needed nothing to.
                is Submitted.Built -> {
                    problem = null
                    val saved = LibraryItemOutcome.Saved(submitted.item, submitting)
                    write(LibraryItemOutcome.Action.Save, closes = true, { reported(it ?: saved) }) {
                        LibraryChange.Write(kind.withItem(it, submitted.item, existing), null)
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
            failure = null
            val item = existing ?: return@whenFree
            if (usedBy.isNotEmpty()) return@whenFree
            write(LibraryItemOutcome.Action.Delete, closes = true, { reported(it ?: LibraryItemOutcome.Deleted) }) {
                if (kind.usedBy(it, item).isEmpty()) {
                    LibraryChange.Write(kind.without(it, item), null)
                } else {
                    LibraryChange.Keep(LibraryItemOutcome.InUse)
                }
            }
        }
    }

    /**
     * [change] written now, the editor staying open, then [written]: a workout's quick-added exercise,
     * which goes into the library before the block that uses it. Straight to the gate, not queued behind
     * a write in flight: one tapped while a write lands is dropped, so a second tap can neither write
     * twice nor take the queue's one slot from a Save or a Delete waiting behind it. A refusal shows as a
     * Save's, and nothing is [reported]: it is neither.
     */
    fun writeAside(
        change: (Library) -> Library,
        written: () -> Unit,
    ) = write(LibraryItemOutcome.Action.Save, closes = false, { if (it == null) written() }) {
        LibraryChange.Write(change(it), null)
    }

    /**
     * [change] applied to the library as it is now, read under its lock, then [done] with why it didn't
     * land, or null once it has, which [closes] the editor or doesn't. A [LibraryChange.Keep] of
     * [LibraryItemOutcome.InUse] writes nothing and leaves the editor as it was, the library it was refused
     * against shown.
     */
    private fun write(
        action: LibraryItemOutcome.Action,
        closes: Boolean,
        done: suspend (LibraryItemOutcome.Unwritten?) -> Unit,
        change: (Library) -> LibraryChange<LibraryItemOutcome.Unwritten?>,
    ) {
        files.library ?: return
        writes.write(
            closes,
            write = {
                var kept: LibraryItemOutcome.Unwritten? = null
                val refused = libraryWriteOrRefusal { kept = files.changeLibrary(change) }
                refused?.let { LibraryItemOutcome.Refused(action, it) } ?: kept
            },
        ) { unwritten ->
            failure = unwritten as? LibraryItemOutcome.Refused
            done(unwritten)
        }
    }
}
