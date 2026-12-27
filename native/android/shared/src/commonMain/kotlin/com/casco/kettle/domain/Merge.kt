package com.casco.kettle.domain

/**
 * What an import added and replaced, by id, held by `conformance/merge.yaml`. Each list is
 * in the order the incoming file had it.
 */
data class MergeSummary(
    val newExercises: List<String>,
    val updatedExercises: List<String>,
    val newWorkouts: List<String>,
    val updatedWorkouts: List<String>,
    val newPrograms: List<String>,
    val updatedPrograms: List<String>,
)

/**
 * Why a merge was refused, as data rather than a sentence: the import screen renders it. Every field
 * is a user-authored id or day label, so it is shown verbatim, never translated.
 */
sealed interface MergeError {
    data class UnknownExercise(
        val workoutId: String,
        val exerciseId: String,
    ) : MergeError

    data class UnknownWorkout(
        val programId: String,
        val week: Long,
        val day: String?,
        val workoutId: String,
    ) : MergeError

    /** Exercise [exerciseId]'s `next:` names [nextId], which the library doesn't have (#715). */
    data class UnknownNext(
        val exerciseId: String,
        val nextId: String,
    ) : MergeError

    /** Exercise [exerciseId]'s `next:` names [nextId], an exercise of another type: a ladder is one type. */
    data class NextOfOtherType(
        val exerciseId: String,
        val nextId: String,
    ) : MergeError

    /** Following `next:` from [exerciseId] comes back to it, itself included: a ladder has a top. */
    data class NextLoops(
        val exerciseId: String,
    ) : MergeError
}

sealed interface MergeResult {
    data class Ok(
        val library: Library,
        val summary: MergeSummary,
    ) : MergeResult

    data class Refused(
        val error: MergeError,
    ) : MergeResult
}

/**
 * An import: an incoming item replaces the existing one
 * with its id whole, never field by field, or is appended if it's new. Existing items keep their
 * place, which a [LinkedHashMap] does on replace as a JS `Map` does. The version is the existing
 * file's.
 *
 * The merged whole is then checked for dangling references, since an import can satisfy a reference
 * with an exercise the user already has, or break one by replacing the workout that held it. Ids
 * can't collide by construction, and every type and config was checked when each side was parsed.
 */
fun mergeLibraries(
    existing: Library,
    incoming: Library,
): MergeResult {
    val exercises = mergeById(existing.exercises, incoming.exercises) { it.id }
    val workouts = mergeById(existing.workouts, incoming.workouts) { it.id }
    val programs = mergeById(existing.programs, incoming.programs) { it.id }
    val library = Library(existing.version, exercises.merged, workouts.merged, programs.merged)

    return danglingReference(library)?.let(MergeResult::Refused) ?: MergeResult.Ok(
        library,
        MergeSummary(
            newExercises = exercises.added,
            updatedExercises = exercises.updated,
            newWorkouts = workouts.added,
            updatedWorkouts = workouts.updated,
            newPrograms = programs.added,
            updatedPrograms = programs.updated,
        ),
    )
}

private class MergedById<T>(
    val merged: List<T>,
    val added: List<String>,
    val updated: List<String>,
)

private fun <T> mergeById(
    existing: List<T>,
    incoming: List<T>,
    id: (T) -> String,
): MergedById<T> {
    val added = mutableListOf<String>()
    val updated = mutableListOf<String>()
    val byId = existing.associateByTo(LinkedHashMap(), id)
    for (item in incoming) {
        if (id(item) in byId) updated += id(item) else added += id(item)
        byId[id(item)] = item
    }
    return MergedById(byId.values.toList(), added, updated)
}

/** The first reference the merged library can't resolve, in file order, or null when there is none. */
private fun danglingReference(library: Library): MergeError? =
    unknownExercise(library) ?: unknownWorkout(library) ?: ladderProblem(library.exercises)

private fun unknownExercise(library: Library): MergeError? {
    val exerciseIds = library.exercises.mapTo(HashSet()) { it.id }
    return library.workouts.firstNotNullOfOrNull { workout ->
        val missing = workout.blocks.flatMap(::blockExerciseIds).firstOrNull { it !in exerciseIds }
        missing?.let { MergeError.UnknownExercise(workout.id, it) }
    }
}

private fun unknownWorkout(library: Library): MergeError? {
    val workoutIds = library.workouts.mapTo(HashSet()) { it.id }
    return library.programs.firstNotNullOfOrNull { program ->
        // A rest week names no workout, so only training weeks can dangle.
        val missing = program.weeks.filterIsInstance<ProgramWeek.Training>().firstOrNull { it.workoutId !in workoutIds }
        missing?.let { MergeError.UnknownWorkout(program.id, it.week, it.day, it.workoutId) }
    }
}

private fun blockExerciseIds(block: WorkoutBlock): List<String> =
    when (block) {
        is WorkoutBlock.ExerciseBlock -> listOf(block.exerciseId)
        is WorkoutBlock.Circuit -> block.members.map { it.exerciseId }
    }

/**
 * The first exercise whose `next:` doesn't make a ladder, in file order (#715): it names nothing, an
 * exercise of another type, or a chain that comes back to where it started. Checked on the merged
 * whole for the reason the other references are: an import can satisfy a link with an exercise the
 * user already has, or break one by replacing it with another type. Also the editor's check
 * ([ladderProblem] on the library as Save would leave it).
 */
fun ladderProblem(exercises: List<Exercise>): MergeError? {
    val byId = exercises.associateBy { it.id }
    // One pass over the links, not a walk from every exercise (#724): at the import cap a long chain made
    // that quadratic, and a merged library grows past the cap over repeated imports.
    val looping = onLoops(byId)
    return exercises.firstNotNullOfOrNull { exercise ->
        // A duplicate id's other entry isn't the one the links reach, so it's asked the slow way.
        val loops = { if (byId[exercise.id] === exercise) exercise.id in looping else loopsBack(exercise, byId) }
        linkProblem(exercise, byId, loops)
    }
}

/**
 * The ids on a `next:` loop among [byId]: each exercise names at most one next, so following the links
 * from every exercise once, marking where each walk has been, finds every loop in linear time.
 */
private fun onLoops(byId: Map<String, Exercise>): Set<String> {
    val done = HashSet<String>()
    val looping = HashSet<String>()
    for (start in byId.keys) {
        val path = LinkedHashSet<String>()
        var at: String? = start
        while (at != null && at in byId && at !in done && path.add(at)) at = byId.getValue(at).next
        // Stopped on its own path: from there to the end of the path is a loop.
        if (at != null && at in path) looping += path.dropWhile { it != at }
        done += path
    }
    return looping
}

/**
 * What's wrong with [exercise]'s own `next:` among [byId], or null: the editor asks this of the one
 * exercise it saves, so a link some other exercise holds can't refuse an unrelated Save.
 */
internal fun linkProblem(
    exercise: Exercise,
    byId: Map<String, Exercise>,
    loops: () -> Boolean = { loopsBack(exercise, byId) },
): MergeError? {
    val nextId = exercise.next ?: return null
    val next = byId[nextId]
    return when {
        next == null -> MergeError.UnknownNext(exercise.id, nextId)
        next.config.type != exercise.config.type -> MergeError.NextOfOtherType(exercise.id, nextId)
        loops() -> MergeError.NextLoops(exercise.id)
        else -> null
    }
}

/** Whether following `next:` from [start] reaches [start] again. */
private fun loopsBack(
    start: Exercise,
    byId: Map<String, Exercise>,
): Boolean = reaches(start.next, start.id, byId)

/** Whether following `next:` links from [from] (itself included) arrives at [target]; each id is visited once. */
internal fun reaches(
    from: String?,
    target: String,
    byId: Map<String, Exercise>,
): Boolean {
    val seen = HashSet<String>()
    var at = from
    while (at != null && seen.add(at)) {
        if (at == target) return true
        at = byId[at]?.next
    }
    return false
}
