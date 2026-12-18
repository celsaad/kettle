package com.casco.kettle.shell.workouteditor

import com.casco.kettle.domain.Library
import com.casco.kettle.domain.Workout
import com.casco.kettle.domain.WorkoutDraft
import com.casco.kettle.domain.WorkoutProblem
import com.casco.kettle.domain.WorkoutSubmit
import com.casco.kettle.domain.programsUsing
import com.casco.kettle.domain.submitWorkout
import com.casco.kettle.domain.withWorkout
import com.casco.kettle.domain.withoutWorkout
import com.casco.kettle.shell.files.LibraryItemKind
import com.casco.kettle.shell.files.Submitted

/** A workout's rules for its [com.casco.kettle.shell.files.LibraryItemEditor]. */
internal object WorkoutKind : LibraryItemKind<Workout, WorkoutDraft, WorkoutProblem> {
    override fun nameOf(item: Workout) = item.name

    override fun draftName(draft: WorkoutDraft) = draft.name

    /** A new name answers a taken one, which named the old. */
    override fun answers(
        problem: WorkoutProblem,
        before: WorkoutDraft,
        after: WorkoutDraft,
    ) = problem is WorkoutProblem.NameTaken && after.name != before.name

    override fun submit(
        draft: WorkoutDraft,
        existing: Workout?,
        library: Library,
    ): Submitted<Workout, WorkoutProblem> =
        when (val submitted = submitWorkout(draft, existing, library.workouts)) {
            is WorkoutSubmit.Refused -> Submitted.Refused(submitted.problem)
            is WorkoutSubmit.Built -> Submitted.Built(submitted.workout)
        }

    override fun withItem(
        latest: Library,
        item: Workout,
        existing: Workout?,
    ) = latest.withWorkout(item)

    override fun without(
        latest: Library,
        item: Workout,
    ) = latest.withoutWorkout(item.id)

    /** The programs with a week pointing at it, which a delete would leave resolving to nothing. */
    override fun usedBy(
        library: Library,
        item: Workout,
    ) = programsUsing(library, item.id).map { it.name }
}
