package com.casco.kettle.shell.files

import com.casco.kettle.domain.Exercise
import com.casco.kettle.domain.ExerciseConfig
import com.casco.kettle.domain.ExerciseDraft
import com.casco.kettle.domain.ExerciseProblem
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.Program
import com.casco.kettle.domain.ProgramDraft
import com.casco.kettle.domain.ProgramProblem
import com.casco.kettle.domain.ProgramWeek
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.domain.Workout
import com.casco.kettle.domain.WorkoutBlock
import com.casco.kettle.domain.WorkoutDraft
import com.casco.kettle.domain.WorkoutProblem
import com.casco.kettle.domain.draftOf
import com.casco.kettle.domain.programDraftOf
import com.casco.kettle.domain.workoutDraftOf
import com.casco.kettle.shell.exerciseeditor.ExerciseKind
import com.casco.kettle.shell.programeditor.ProgramKind
import com.casco.kettle.shell.workouteditor.WorkoutKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.IOException

/**
 * The lifecycle every library item's editor shares (#636), once per kind: the cases each editor's
 * Robolectric suite used to carry a copy of. What's the kind's own (its fields, "Open it", the words of a
 * refusal) stays in that editor's screen test.
 */
abstract class LibraryItemEditorTest<T : Any, D : Any, P : Any> {
    internal abstract val kind: LibraryItemKind<T, D, P>

    /** The item being edited, which nothing points at. */
    abstract val item: T

    /** Another item of the same kind, whose name an edit can take. */
    abstract val other: T

    /** The library holding [items], and whatever they need to resolve. */
    abstract fun libraryOf(items: List<T>): Library

    /**
     * [library] with something now pointing at [item], which a delete would leave dangling; null for a
     * kind nothing can point at (a program), whose in-use cases are skipped.
     */
    abstract val usingItem: ((Library) -> Library)?

    abstract fun draftOf(item: T): D

    abstract fun renamed(
        draft: D,
        name: String,
    ): D

    abstract fun nameOf(item: T): String

    /** The refusal for a name [owner] already has. */
    abstract fun taken(owner: T): P

    abstract fun idsIn(library: Library): List<String>

    abstract fun idOf(item: T): String

    private val scope = CoroutineScope(Dispatchers.Unconfined + Job())
    private val reported = mutableListOf<LibraryItemOutcome<T, D>>()
    private lateinit var files: Files
    private lateinit var latest: LatestFiles

    private fun editing(vararg library: T): LibraryItemEditor<T, D, P> {
        files = Files(libraryOf(library.toList()))
        latest = LatestFiles(files, scope, io = Dispatchers.Unconfined).apply { reread() }
        return LibraryItemEditor(item, draftOf(item), kind, latest, scope) { reported += it }
    }

    /**
     * Built on the library as it is under the lock (#610), not as the editor opened it: a write that
     * landed behind the editor, an adopt before its post, is kept.
     */
    @Test
    fun `saves the edit into the library as it is now, and closes`() {
        val editor = editing(item)
        editor.draft = renamed(editor.draft, "Renamed")
        assertTrue(editor.changed)
        files.rewrite { libraryOf(listOf(item, other)) }

        editor.save()

        val written = files.written.single()
        assertEquals(listOf(idOf(item), idOf(other)), idsIn(written))
        assertEquals(listOf("Renamed"), reported.map { nameOf((it as LibraryItemOutcome.Saved).item) })
        assertTrue(editor.closed)
    }

    /** What follows a save (a program's log carry) reckons from the draft Save built from, not a later one. */
    @Test
    fun `reports the draft the save was built from, not one typed while it landed`() {
        val editor = editing(item)
        val saving = renamed(editor.draft, "Renamed")
        editor.draft = saving
        files.onWrite = { editor.draft = renamed(editor.draft, "Typed meanwhile") }

        editor.save()

        assertEquals(listOf(saving), reported.map { (it as LibraryItemOutcome.Saved).draft })
    }

    @Test
    fun `refuses a name another item has, writing nothing, until the name is retyped`() {
        val editor = editing(item, other)
        editor.draft = renamed(editor.draft, nameOf(other))

        editor.save()
        assertEquals(taken(other), editor.problem)
        assertEquals(emptyList<Library>(), files.written)
        assertEquals(emptyList<LibraryItemOutcome<T, D>>(), reported)

        editor.draft = renamed(editor.draft, "Something else")
        assertNull(editor.problem)
    }

    @Test
    fun `deletes an item nothing uses once confirmed, and closes`() {
        val editor = editing(item, other)
        editor.askToDelete()
        assertTrue(editor.confirmingDelete)

        editor.delete()

        assertEquals(listOf(idOf(other)), idsIn(files.written.single()))
        assertEquals(listOf(LibraryItemOutcome.Deleted), reported)
    }

    @Test
    fun `deletes nothing when the confirm is cancelled`() {
        val editor = editing(item)
        editor.askToDelete()
        editor.dismissDelete()

        assertFalse(editor.confirmingDelete)
        assertEquals(emptyList<Library>(), files.written)
        assertEquals(emptyList<LibraryItemOutcome<T, D>>(), reported)
    }

    /**
     * The library is read again while the confirm is up: something that started using the item stops the
     * delete there, before it takes the library's lock, which the check under it would otherwise repeat.
     */
    @Test
    fun `checks again at the confirm, against the library as it is by then`() {
        val editor = editing(item)
        editor.askToDelete()
        files.rewrite(assumeUsable())
        latest.reread()
        val reads = files.reads

        editor.delete()

        assertEquals(reads, files.reads)
        assertEquals(emptyList<Library>(), files.written)
        assertEquals(emptyList<LibraryItemOutcome<T, D>>(), reported)
        assertEquals(1, editor.usedBy.size)
    }

    /**
     * Something starts using the item while the confirm is up, and lands on the disk before it is shown,
     * as an adopt's write does before its post (#610): the check under the lock still sees it.
     */
    @Test
    fun `checks again under the lock, against a library not yet shown`() {
        val editor = editing(item)
        editor.askToDelete()
        files.rewrite(assumeUsable())

        editor.delete()

        assertEquals(emptyList<Library>(), files.written)
        assertEquals(listOf(LibraryItemOutcome.InUse), reported)
        assertFalse(editor.closed)
        // The library the delete was refused against is shown, so the Delete row says why.
        assertEquals(1, editor.usedBy.size)
    }

    /** A Save after the Delete landed would write the deleted item back (#612). */
    @Test
    fun `keeps a deleted item deleted through a Save tapped after the delete has landed`() {
        val editor = editing(item)
        editor.askToDelete()
        editor.delete()
        editor.draft = renamed(editor.draft, "Renamed")

        editor.save()

        assertEquals(listOf(emptyList<String>()), files.written.map(::idsIn))
        assertEquals(listOf(LibraryItemOutcome.Deleted), reported)
    }

    /** The refusal is cleared as the retry starts, not once it lands: a second refusal reads as new. */
    @Test
    fun `stays open and says why when the disk refuses a Save`() {
        val editor = editing(item)
        files.refuseWrites = true
        editor.draft = renamed(editor.draft, "Renamed")

        editor.save()

        val refused = LibraryItemOutcome.Refused(LibraryItemOutcome.Action.Save, LibraryWriteRefusal.Disk("disk full"))
        assertEquals(refused, editor.failure)
        assertEquals(listOf<LibraryItemOutcome<T, D>>(refused), reported)
        assertFalse(editor.closed)

        files.refuseWrites = false
        var whileWriting: LibraryItemOutcome<T, D>? = refused
        files.onWrite = { whileWriting = editor.failure }
        editor.save()
        assertNull(whileWriting)
        assertNull(editor.failure)
        assertEquals(refused, reported.first())
        assertTrue(reported.last() is LibraryItemOutcome.Saved)
    }

    /** A Save's refusal is cleared as the Delete starts: it isn't about the write now landing. */
    @Test
    fun `stays open and says why when the disk refuses a Delete`() {
        val editor = editing(item)
        files.refuseWrites = true
        editor.save()
        var whileWriting = editor.failure
        files.onWrite = { whileWriting = editor.failure }
        reported.clear()
        editor.askToDelete()

        editor.delete()

        assertNull(whileWriting)

        val refused =
            LibraryItemOutcome.Refused(
                LibraryItemOutcome.Action.Delete,
                LibraryWriteRefusal.Disk("disk full"),
            )
        assertEquals(refused, editor.failure)
        assertEquals(listOf<LibraryItemOutcome<T, D>>(refused), reported)
        assertFalse(editor.closed)
    }

    private fun assumeUsable(): (Library) -> Library {
        val using = usingItem
        assumeTrue("nothing can point at this kind", using != null)
        return using!!
    }

    private class Files(
        private var library: Library,
    ) : FakeStoredFiles() {
        val written = mutableListOf<Library>()
        var refuseWrites = false
        var reads = 0
        var onWrite: () -> Unit = {}

        override fun library(): Library {
            reads += 1
            return library
        }

        /** A write landing on the disk behind the editor, as an adopt's does before its post. */
        fun rewrite(change: (Library) -> Library) {
            library = change(library)
        }

        override fun writeLibrary(library: Library) {
            onWrite()
            if (refuseWrites) throw IOException("disk full")
            written += library
            this.library = library
        }
    }
}

class ExerciseItemEditorTest : LibraryItemEditorTest<Exercise, ExerciseDraft, ExerciseProblem>() {
    override val kind = ExerciseKind(UnitSystem.METRIC)
    override val item = Exercise("pull-ups", "Pull-ups", ExerciseConfig.Reps(3, 8, restSec = 90.0))
    override val other = Exercise("squat", "Squat", ExerciseConfig.Reps(5, 5, targetWeightKg = 100.0, restSec = 120.0))

    override fun libraryOf(items: List<Exercise>) = Library(1, items, emptyList(), emptyList())

    override val usingItem: (Library) -> Library = { library ->
        library.copy(workouts = listOf(Workout("pull-day", "Pull day", listOf(WorkoutBlock.ExerciseBlock(item.id)))))
    }

    override fun draftOf(item: Exercise) = draftOf(item, UnitSystem.METRIC)

    override fun renamed(
        draft: ExerciseDraft,
        name: String,
    ) = draft.copy(name = name)

    override fun nameOf(item: Exercise) = item.name

    override fun taken(owner: Exercise) = ExerciseProblem.NameTaken(owner)

    override fun idsIn(library: Library) = library.exercises.map { it.id }

    override fun idOf(item: Exercise) = item.id
}

class WorkoutItemEditorTest : LibraryItemEditorTest<Workout, WorkoutDraft, WorkoutProblem>() {
    private val pullUps = Exercise("pull-ups", "Pull-ups", ExerciseConfig.Reps(3, 8, restSec = 90.0))
    override val kind = WorkoutKind
    override val item = Workout("pull-day", "Pull day", listOf(WorkoutBlock.ExerciseBlock(pullUps.id)))
    override val other = Workout("back-day", "Back day", listOf(WorkoutBlock.ExerciseBlock(pullUps.id)))

    override fun libraryOf(items: List<Workout>) = Library(1, listOf(pullUps), items, emptyList())

    override val usingItem: (Library) -> Library = { library ->
        library.copy(programs = listOf(Program("base", "Base", listOf(ProgramWeek.Training(1, workoutId = item.id)))))
    }

    override fun draftOf(item: Workout) = workoutDraftOf(item)

    override fun renamed(
        draft: WorkoutDraft,
        name: String,
    ) = draft.copy(name = name)

    override fun nameOf(item: Workout) = item.name

    override fun taken(owner: Workout) = WorkoutProblem.NameTaken(owner)

    override fun idsIn(library: Library) = library.workouts.map { it.id }

    override fun idOf(item: Workout) = item.id
}

class ProgramItemEditorTest : LibraryItemEditorTest<Program, ProgramDraft, ProgramProblem>() {
    private val pushDay = Workout("push-day", "Push day", listOf(WorkoutBlock.ExerciseBlock("push-ups")))
    override val kind = ProgramKind
    override val item = Program("base", "Base", listOf(ProgramWeek.Training(1, workoutId = pushDay.id)))
    override val other = Program("peak", "Peak", listOf(ProgramWeek.Training(1, workoutId = pushDay.id)))

    override fun libraryOf(items: List<Program>) =
        Library(
            1,
            listOf(Exercise("push-ups", "Push-ups", ExerciseConfig.Reps(3, 10, restSec = 60.0))),
            listOf(pushDay),
            items,
        )

    override val usingItem = null

    override fun draftOf(item: Program) = programDraftOf(item)

    override fun renamed(
        draft: ProgramDraft,
        name: String,
    ) = draft.copy(name = name)

    override fun nameOf(item: Program) = item.name

    override fun taken(owner: Program) = ProgramProblem.NameTaken(owner)

    override fun idsIn(library: Library) = library.programs.map { it.id }

    override fun idOf(item: Program) = item.id
}
