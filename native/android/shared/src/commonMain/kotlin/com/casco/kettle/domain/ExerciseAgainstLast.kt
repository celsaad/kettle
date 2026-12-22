package com.casco.kettle.domain

/**
 * One exercise on the completion screen's "Against last time" (#416): what it put up today, and how
 * that compares with the last finished session that had it.
 *
 * [result] is today's entry, the best one when the exercise was logged twice. [change] is today's best
 * less last time's, in stored units (kilograms for a weight), and null where there is nothing to compare
 * on: interval work, a last time on a different measure, or [firstTime]. [repsChange] is the heaviest
 * set's reps less last time's where the weight held: the commonest way a loaded lift moves, which a
 * weight-only [change] would call no change. [timeChange] is a loaded distance's best set's time less
 * last time's, in seconds, where the load held, so negative is faster (#669); its [change] is the load's,
 * and only between two loaded sets. Neither is set across two distances, which aren't one comparison.
 */
data class ExerciseAgainstLast(
    val exerciseId: String,
    val exerciseName: String,
    val result: EntryResult,
    val kind: RecordKind?,
    val change: Double?,
    val firstTime: Boolean,
    val repsChange: Long? = null,
    val timeChange: Double? = null,
)

/**
 * Each exercise [session] logged, in the order it first appears (zero work is the caller's to take out,
 * as `withoutZeroWork` does: a skipped set is no result), against the newest other finished
 * session in [sessions] that logged it. Rests are left out. "First time" means no finished session
 * before this one logged the exercise at all, by any measure.
 */
fun againstLastTime(
    session: Session,
    sessions: List<Session>,
    exercises: List<Exercise>,
): List<ExerciseAgainstLast> {
    val started = session.startedInstant()
    val before =
        sessions
            .filter { it.id != session.id && it.endedAt != null }
            .mapNotNull { other -> other.startedInstant()?.let { other to it } }
            .filter { (_, at) -> started == null || at < started }
            .sortedByDescending { (_, at) -> at }
            .map { (other) -> other }
    return session.entries
        .filter { it !is SessionEntry.Rest }
        .groupBy { it.exercise }
        .map { (exerciseId, entries) ->
            val best = todayBest(entries)
            val last = before.firstOrNull { other -> other.entries.any { it.exercise == exerciseId } }
            val lastBest =
                best?.let { (_, today) ->
                    last
                        ?.entries
                        ?.filter { it.exercise == exerciseId }
                        ?.mapNotNull(::entryBest)
                        ?.filter { it.kind == today.kind }
                        ?.maxWithOrNull(compareBy<EntryBest> { it.value }.thenBy { it.reps }.byRankFor(today.kind))
                }
            val lastEntries = last?.entries?.filter { it.exercise == exerciseId }.orEmpty()
            val held =
                best != null && lastBest != null && best.second.kind == RecordKind.HeaviestSet &&
                    best.second.value == lastBest.value
            val loadedDistance = loadedDistanceChange(best?.second?.loadedDistance, lastBest?.loadedDistance)
            ExerciseAgainstLast(
                exerciseId = exerciseId,
                exerciseName = exerciseName(exercises, exerciseId),
                result = sessionEntryResult(best?.first ?: entries.first()),
                kind = best?.second?.kind,
                change =
                    if (best?.second?.kind == RecordKind.LoadedDistance) {
                        loadedDistance?.first
                    } else {
                        lastBest?.let { best.second.value - it.value }
                    },
                firstTime = last == null,
                repsChange =
                    if (held) {
                        repsAt(
                            best.second.value,
                            entries,
                        ) - repsAt(lastBest.value, lastEntries)
                    } else {
                        null
                    },
                timeChange = loadedDistance?.second,
            )
        }
}

/** Today's best of [entries] for the exercise, on the kind it's measured by, with its entry. */
private fun todayBest(entries: List<SessionEntry>): Pair<SessionEntry, EntryBest>? =
    entries
        .mapNotNull { entry ->
            entryBest(entry)?.let { entry to it }
        }.let { bests ->
            val kind = preferredKind(bests)
            bests.filter { it.second.kind == kind }
        }.let { bests ->
            bests.maxWithOrNull(byBest.byRankFor(bests.firstOrNull()?.second?.kind) { it.second })
        }

/**
 * A loaded distance's load change and time change against last time's best set: the load only between
 * two loaded sets, the time only where the load held, a missing load holding against a missing one.
 * Null across two distances.
 */
private fun loadedDistanceChange(
    today: LoadedDistanceBest?,
    last: LoadedDistanceBest?,
): Pair<Double?, Double?>? {
    if (today == null || last == null || today.distanceMeters != last.distanceMeters) return null
    val load = if (today.loaded && last.loaded) (today.weightKg ?: 0.0) - (last.weightKg ?: 0.0) else null
    val held = (today.weightKg ?: 0.0) == (last.weightKg ?: 0.0)
    return load to (today.durationSec - last.durationSec).takeIf { held }
}

/**
 * This order, or for a loaded distance [entryBest]'s own ranking, since its value is a load or a time
 * and so can't rank one entry against another on its own.
 */
private fun <T> Comparator<T>.byRankFor(
    kind: RecordKind?,
    best: (T) -> EntryBest,
): Comparator<T> =
    if (kind == RecordKind.LoadedDistance) {
        Comparator { a, b ->
            when {
                best(a) beats best(b) -> 1
                best(b) beats best(a) -> -1
                else -> 0
            }
        }
    } else {
        this
    }

private fun Comparator<EntryBest>.byRankFor(kind: RecordKind?): Comparator<EntryBest> = byRankFor(kind) { it }

/**
 * The most reps any set at [weightKg] put up across [entries]: a 5, 5, 8 top-set day against 5, 5, 7
 * is a rep gained, where `entryBest`'s first-of-equals set would read 5 against 5. Kept here rather than
 * in `entryBest`, whose first-of-equals the records' goldens hold.
 */
private fun repsAt(
    weightKg: Double,
    entries: List<SessionEntry>,
): Long =
    entries
        .filterIsInstance<SessionEntry.Reps>()
        .flatMap { it.sets }
        .filter { it.weightKg == weightKg }
        .maxOfOrNull { it.reps } ?: 0

/** The better of two entries of one exercise: the higher value, then, at one weight, more reps. */
private val byBest = compareBy<Pair<SessionEntry, EntryBest>> { it.second.value }.thenBy { it.second.reps }

/**
 * One measure per exercise: weight where any of its entries carried one, so a weighted block and a
 * bodyweight one aren't ranked kilograms against reps. The first other kind logged otherwise.
 */
private fun preferredKind(bests: List<Pair<SessionEntry, EntryBest>>): RecordKind? =
    bests.firstOrNull { it.second.kind == RecordKind.HeaviestSet }?.second?.kind ?: bests.firstOrNull()?.second?.kind
