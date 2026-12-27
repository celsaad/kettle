package com.casco.kettle.domain

// Exercise ladders (#715): an exercise's `next:` names the harder variation after it. A merge refuses
// a link that doesn't make a ladder (`ladderProblem` in Merge.kt); these read one as the app shows it,
// which has to survive a link an edit or a hand-written file left broken.

/**
 * The harder variation after [exercise] among [exercises]: the one its `next:` names, if that is a
 * different exercise of the same type. A link that names nothing, another type or itself reads as
 * none rather than failing, since only an import checks the whole ladder.
 */
fun nextExercise(
    exercise: Exercise,
    exercises: List<Exercise>,
): Exercise? {
    val nextId = exercise.next?.takeIf { it != exercise.id } ?: return null
    return exercises.firstOrNull { it.id == nextId }?.takeIf { it.config.type == exercise.config.type }
}

/**
 * The easier variation before [exercise]: the one exercise whose [nextExercise] it is. `previous` is
 * never stored, so two exercises naming the same next leave it none rather than one picked at random.
 */
fun previousExercise(
    exercise: Exercise,
    exercises: List<Exercise>,
): Exercise? =
    // [nextExercise] read backwards without a lookup per candidate: one pass, as a library near the
    // import cap is thousands long.
    exercises
        .filter { it.next == exercise.id && it.id != exercise.id && it.config.type == exercise.config.type }
        .singleOrNull()

/**
 * What the editor's "Next exercise" picker offers [exercise], an exercise of [type] (null while it's
 * new): every other exercise of that type, less those whose own ladder already leads back to it, since
 * picking one would close a loop the Save would refuse. A new exercise has no id anything names yet.
 */
fun nextChoices(
    exercise: Exercise?,
    type: ExerciseType,
    exercises: List<Exercise>,
): List<Exercise> {
    val byId = exercises.associateBy { it.id }
    return exercises.filter { candidate ->
        candidate.config.type == type &&
            candidate.id != exercise?.id &&
            (exercise == null || !reaches(candidate.id, exercise.id, byId))
    }
}

/**
 * The ids on a `next:` loop among [byId] ([ladderProblem], #724): each exercise names at most one next,
 * so following the links from every exercise once, marking where each walk has been, finds every loop
 * in linear time.
 */
internal fun onLoops(byId: Map<String, Exercise>): Set<String> {
    val done = HashSet<String>()
    val looping = HashSet<String>()
    for (start in byId.keys) {
        val path = LinkedHashSet<String>()
        var at: String? = start
        // A walk ends at no next, a link to nothing, where an earlier walk went, or back on itself.
        while (at != null && at !in done && path.add(at)) at = byId[at]?.next?.takeIf { it in byId }
        // Stopped on its own path: from there to the end of the path is a loop.
        if (at != null && at in path) looping += path.dropWhile { it != at }
        done += path
    }
    return looping
}
