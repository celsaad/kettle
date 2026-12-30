package com.casco.kettle.shell.exerciseeditor

import com.casco.kettle.domain.Exercise
import com.casco.kettle.domain.ExerciseConfig
import com.casco.kettle.domain.ExerciseDraft
import com.casco.kettle.domain.ExerciseProblem
import com.casco.kettle.domain.ExerciseSubmit
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.domain.savesSameAs
import com.casco.kettle.domain.submitExercise
import com.casco.kettle.domain.withExercise
import com.casco.kettle.domain.withoutExercise
import com.casco.kettle.domain.workoutsUsing
import com.casco.kettle.shell.files.DraftRules
import com.casco.kettle.shell.files.LibraryItemKind
import com.casco.kettle.shell.files.Submitted

/**
 * An exercise's rules for its [com.casco.kettle.shell.files.LibraryItemEditor]: read in [units], the
 * ones the editor opened in, and refused while [pending] holds text left in the equipment field (#634).
 */
internal class ExerciseKind(
    private val units: UnitSystem,
    private val pending: () -> String? = { null },
) : LibraryItemKind<Exercise, ExerciseDraft, ExerciseProblem>,
    DraftRules<ExerciseDraft, ExerciseProblem> by ExerciseDraftRules {
    override fun nameOf(item: Exercise) = item.name

    override fun same(
        draft: ExerciseDraft,
        other: ExerciseDraft,
    ) = draft.savesSameAs(other)

    /**
     * Text left in the equipment field would be lost without a word (#634): asked after the draft's own
     * problems, so a blank name still says what's missing first.
     */
    override fun submit(
        draft: ExerciseDraft,
        existing: Exercise?,
        library: Library,
    ): Submitted<Exercise, ExerciseProblem> {
        val pending = pending()
        return when (val submitted = submitExercise(draft, existing, units, library.exercises)) {
            is ExerciseSubmit.Refused -> Submitted.Refused(submitted.problem)
            is ExerciseSubmit.Built if pending != null -> Submitted.Refused(ExerciseProblem.EquipmentPending(pending))
            is ExerciseSubmit.Built -> Submitted.Built(submitted.exercise)
        }
    }

    override fun withItem(
        latest: Library,
        item: Exercise,
        existing: Exercise?,
    ) = latest.withExercise(item.keepingLoadOf(existing, latest))

    override fun without(
        latest: Library,
        item: Exercise,
    ) = latest.withoutExercise(item.id)

    /** The workouts using it, plain or in a circuit. */
    override fun usedBy(
        library: Library,
        item: Exercise,
    ) = workoutsUsing(library, item.id).map { it.name }
}

/** An exercise draft's rules, the editor's and the quick-add's both. */
internal object ExerciseDraftRules : DraftRules<ExerciseDraft, ExerciseProblem> {
    override fun draftName(draft: ExerciseDraft) = draft.name

    override fun isNameTaken(problem: ExerciseProblem) = problem is ExerciseProblem.NameTaken

    /** A ceiling an "Add it" ran into was about the equipment list as it was: an item removed answers it. */
    override fun answers(
        problem: ExerciseProblem,
        before: ExerciseDraft,
        after: ExerciseDraft,
    ) = problem is ExerciseProblem.Equipment && after.equipment != before.equipment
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
