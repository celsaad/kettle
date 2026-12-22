package com.casco.kettle.domain

import kotlin.time.Instant

/**
 * What a logged entry competes on, held by `conformance/records.yaml`. [json] is the kind as the corpus
 * names it, which [recordKey] writes into every key.
 */
enum class RecordKind(
    val json: String,
) {
    HeaviestSet("heaviestSet"),
    MostReps("mostReps"),
    LongestHold("longestHold"),
    MostRounds("mostRounds"),
    ForTimeScore("forTimeScore"),
    LoadedDistance("loadedDistance"),
}

/** A for time's score is a time when finished, so down is the better direction for its trend (#650). */
val RecordKind.lowerIsBetter: Boolean get() = this == RecordKind.ForTimeScore

/**
 * What an entry puts up for a record, and which record it competes for. [value] is the number shown;
 * [rank] is what competes, compared in order, higher winning ([beats]), which for most kinds is [value]
 * alone. An AMRAP ranks its load, then rounds, then extra reps; a for time a finish over none, then rounds,
 * then load, then the faster time, or the extra reps and the earlier stop when unfinished (#650, #672).
 * A loaded distance ranks the distance, then the best set's load, then its faster time (#669), and shows
 * that set's load, or its time when it carried none.
 * Kept apart from [value] so the order never leaks into a number on screen. [weightKg] is an AMRAP's or
 * for time's load, [forTime] the run itself, and [loadedDistance] the best set, for the record's own words.
 */
data class EntryBest(
    val kind: RecordKind,
    val value: Double,
    val reps: Long,
    val oneRepMaxKg: Double?,
    val rank: List<Double> = listOf(value),
    val weightKg: Double? = null,
    val forTime: SessionEntry.ForTime? = null,
    val loadedDistance: LoadedDistanceBest? = null,
)

/** A loaded-distance entry's best set: its heaviest, the fastest of those, at the entry's distance. */
data class LoadedDistanceBest(
    val distanceMeters: Double,
    val weightKg: Double?,
    val durationSec: Double,
) {
    val loaded: Boolean get() = (weightKg ?: 0.0) > 0
}

/** Strictly better, so a tie is no record. */
infix fun EntryBest.beats(other: EntryBest): Boolean {
    for (i in 0 until maxOf(rank.size, other.rank.size)) {
        val mine = rank.getOrElse(i) { Double.NEGATIVE_INFINITY }
        val theirs = other.rank.getOrElse(i) { Double.NEGATIVE_INFINITY }
        if (mine != theirs) return mine > theirs
    }
    return false
}

/**
 * `entryBest`, held by `conformance/records.yaml`. Null for
 * an entry that competes for nothing: interval work and rest always, and a set list with no sets.
 */
fun entryBest(entry: SessionEntry): EntryBest? =
    when (entry) {
        is SessionEntry.Reps -> {
            repsBest(entry.sets)
        }

        is SessionEntry.TimedHold -> {
            entry.sets.maxOfOrNull { it.holdSec }?.let { EntryBest(RecordKind.LongestHold, it, 0, null) }
        }

        is SessionEntry.Amrap -> {
            val rounds = entry.roundsCompleted.toDouble()
            val rank = listOf(entry.weightKg ?: 0.0, rounds, (entry.extraReps ?: 0L).toDouble())
            EntryBest(RecordKind.MostRounds, rounds, 0, null, rank, entry.weightKg)
        }

        is SessionEntry.ForTime -> {
            val head = listOf(entry.roundsCompleted.toDouble(), entry.weightKg ?: 0.0)
            val rank =
                if (entry.finished) {
                    listOf(1.0) + head + -entry.elapsedSec
                } else {
                    listOf(0.0) + head + (entry.extraReps ?: 0L).toDouble() + -entry.elapsedSec
                }
            EntryBest(RecordKind.ForTimeScore, entry.elapsedSec, 0, null, rank, entry.weightKg, entry)
        }

        is SessionEntry.LoadedDistance -> {
            loadedDistanceBest(entry)
        }

        is SessionEntry.Hiit, is SessionEntry.Emom, is SessionEntry.Cardio, is SessionEntry.Rest -> {
            null
        }
    }

/**
 * The heaviest set, the fastest of those breaking the tie, and the first of equals keeps it, as
 * [repsBest]'s does. A missing load counts as 0 in the rank, so one ranking covers loaded and unloaded
 * sets alike (#669).
 */
private fun loadedDistanceBest(entry: SessionEntry.LoadedDistance): EntryBest? {
    fun load(set: LoadedDistanceSetLog) = set.weightKg ?: 0.0
    val best =
        entry.sets.reduceOrNull { held, set ->
            val better = load(set) > load(held) || (load(set) == load(held) && set.durationSec < held.durationSec)
            if (better) set else held
        } ?: return null
    val score = LoadedDistanceBest(entry.distanceMeters, best.weightKg, best.durationSec)
    val rank = listOf(entry.distanceMeters, load(best), -best.durationSec)
    val value = if (score.loaded) load(best) else best.durationSec
    return EntryBest(RecordKind.LoadedDistance, value, 0, null, rank, best.weightKg, loadedDistance = score)
}

/** Split on whether a load was logged at all, not on its size: any load competes on load, not reps. */
private fun repsBest(sets: List<RepsSetLog>): EntryBest? {
    val loaded = sets.filter { (it.weightKg ?: 0.0) > 0 }
    return when {
        sets.isEmpty() -> {
            null
        }

        loaded.isEmpty() -> {
            EntryBest(RecordKind.MostReps, sets.maxOf { it.reps }.toDouble(), 0, null)
        }

        else -> {
            // The first of equals: the set that reached the weight first is the one that set it.
            val heaviest = loaded.reduce { best, set -> if (set.weightKg!! > best.weightKg!!) set else best }
            val oneRepMaxKg = loaded.mapNotNull { estimatedOneRepMaxKg(it.weightKg, it.reps) }.maxOrNull()
            EntryBest(RecordKind.HeaviestSet, heaviest.weightKg!!, heaviest.reps, oneRepMaxKg)
        }
    }
}

/**
 * Every best's key, by exercise and kind. Serialized as the JSON array `[id, kind]` rather than
 * joined: ids are hand-written, so any separator is one two ids could collide on.
 */
fun recordKey(
    exerciseId: String,
    kind: RecordKind,
): String = "[${jsonString(exerciseId)},${jsonString(kind.json)}]"

/**
 * Epley: null for a bodyweight set, no reps, or
 * past [MAX_ESTIMABLE_REPS], and a single as itself.
 */
fun estimatedOneRepMaxKg(
    weightKg: Double?,
    reps: Long,
): Double? =
    when {
        weightKg == null || weightKg <= 0 -> null
        reps < 1 || reps > MAX_ESTIMABLE_REPS -> null
        reps == 1L -> weightKg
        else -> weightKg * (1 + reps / EPLEY_REPS)
    }

private const val MAX_ESTIMABLE_REPS = 12
private const val EPLEY_REPS = 30.0

/**
 * What a session beat, for the completion screen: `sessionRecords`,
 * held by `conformance/records.yaml`. [exerciseName] is the user's own and renders verbatim.
 */
sealed interface SessionRecord {
    val kind: RecordKind
    val exerciseId: String
    val exerciseName: String

    /** [oneRepMaxKg] is the best estimate across the entry, which is not always the heaviest set's. */
    data class HeaviestSet(
        override val exerciseId: String,
        override val exerciseName: String,
        val weightKg: Double,
        val reps: Long,
        val oneRepMaxKg: Double?,
    ) : SessionRecord {
        override val kind get() = RecordKind.HeaviestSet
    }

    data class MostReps(
        override val exerciseId: String,
        override val exerciseName: String,
        val reps: Double,
    ) : SessionRecord {
        override val kind get() = RecordKind.MostReps
    }

    data class LongestHold(
        override val exerciseId: String,
        override val exerciseName: String,
        val holdSec: Double,
    ) : SessionRecord {
        override val kind get() = RecordKind.LongestHold
    }

    data class MostRounds(
        override val exerciseId: String,
        override val exerciseName: String,
        val rounds: Double,
        val weightKg: Double? = null,
    ) : SessionRecord {
        override val kind get() = RecordKind.MostRounds
    }

    /** A for time's best run: a time when [finished], else rounds and [extraReps] at [elapsedSec]. */
    data class ForTimeScore(
        override val exerciseId: String,
        override val exerciseName: String,
        val finished: Boolean,
        val rounds: Long,
        val elapsedSec: Double,
        val extraReps: Long?,
        val weightKg: Double?,
    ) : SessionRecord {
        override val kind get() = RecordKind.ForTimeScore
    }

    /** A loaded distance's best set: [weightKg] when it carried a load, and its [durationSec] either way. */
    data class LoadedDistance(
        override val exerciseId: String,
        override val exerciseName: String,
        val distanceMeters: Double,
        val weightKg: Double?,
        val durationSec: Double,
    ) : SessionRecord {
        override val kind get() = RecordKind.LoadedDistance
    }
}

/**
 * What [session] beat across the finished sessions in [priorSessions]: strictly greater, so a tie is no
 * record, and only against a prior best, so a first-ever entry is none either. [session] is skipped in
 * [priorSessions], since a caller reads both from the one log. One record per exercise and kind, the
 * best of them, when one exercise was logged in two blocks.
 */
fun sessionRecords(
    session: Session,
    priorSessions: List<Session>,
    exercises: List<Exercise>,
): List<SessionRecord> {
    val before = bestByKey(priorSessions.filter { it.id != session.id })
    val beaten =
        session.entries
            .mapNotNull { entry -> entryBest(entry)?.let { entry.exercise to it } }
            .filter { (exercise, best) -> before[recordKey(exercise, best.kind)]?.let { best beats it } == true }
    // The first of equals: the block that reached it first keeps the record.
    val strongest = linkedMapOf<String, Pair<String, EntryBest>>()
    for ((exercise, best) in beaten) {
        val key = recordKey(exercise, best.kind)
        val held = strongest[key]?.second
        if (held == null || best beats held) strongest[key] = exercise to best
    }
    return strongest.values.map { (exercise, best) -> recordOf(exercise, exerciseName(exercises, exercise), best) }
}

/** Every finished session's best per exercise and kind, by [recordKey]. */
private fun bestByKey(sessions: List<Session>): Map<String, EntryBest> =
    sessions
        .filter { it.endedAt != null }
        .flatMap { it.entries }
        .mapNotNull { entry -> entryBest(entry)?.let { recordKey(entry.exercise, it.kind) to it } }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, bests) -> bests.reduce { held, best -> if (best beats held) best else held } }

private fun recordOf(
    id: String,
    name: String,
    best: EntryBest,
): SessionRecord =
    when (best.kind) {
        RecordKind.HeaviestSet -> {
            SessionRecord.HeaviestSet(id, name, best.value, best.reps, best.oneRepMaxKg)
        }

        RecordKind.MostReps -> {
            SessionRecord.MostReps(id, name, best.value)
        }

        RecordKind.LongestHold -> {
            SessionRecord.LongestHold(id, name, best.value)
        }

        RecordKind.MostRounds -> {
            SessionRecord.MostRounds(id, name, best.value, best.weightKg)
        }

        RecordKind.ForTimeScore -> {
            val run = requireNotNull(best.forTime)
            SessionRecord.ForTimeScore(
                id,
                name,
                run.finished,
                run.roundsCompleted,
                run.elapsedSec,
                run.extraReps,
                run.weightKg,
            )
        }

        RecordKind.LoadedDistance -> {
            val set = requireNotNull(best.loadedDistance)
            SessionRecord.LoadedDistance(id, name, set.distanceMeters, set.weightKg, set.durationSec)
        }
    }

/**
 * Which sessions set a record **at the time** (#414), for Sessions' PR badge: one pass over the
 * finished [sessions] in the order they started, each entry against the best of every session before
 * it, by [sessionRecords]' rule (strictly greater, and a first-ever entry is no record). Not
 * [sessionRecords] per session, which judges against the whole log, later sessions included, so a
 * record since beaten would lose its badge.
 *
 * Each such session's id maps to the **index in its `entries`** of its first record entry, in the
 * order logged: the entry itself, not its exercise, since a session can log one exercise twice and only
 * one of the two set the record. Sessions that started at the same instant are taken in id order, so the
 * file order can't decide which earns the badge. A session whose `started_at` isn't an instant has no
 * place in the order and is left out, and so is never a record or the best one is judged against.
 */
fun recordsAtTheTime(sessions: List<Session>): Map<String, Int> {
    val bests = HashMap<String, EntryBest>()
    val records = LinkedHashMap<String, Int>()
    val inOrder =
        sessions
            .filter { it.endedAt != null }
            .mapNotNull { session -> session.startedInstant()?.let { session to it } }
            .sortedWith(
                compareBy<Pair<Session, Instant>> { (_, startedAt) ->
                    startedAt
                }.thenBy { (session) -> session.id },
            )
    for ((session, _) in inOrder) {
        val entries =
            session.entries.mapIndexedNotNull {
                index,
                entry,
                ->
                entryBest(entry)?.let { Triple(index, entry.exercise, it) }
            }
        entries
            .firstOrNull { (_, exercise, best) ->
                bests[recordKey(exercise, best.kind)]?.let { best beats it } == true
            }?.let { (index) -> records[session.id] = index }
        for ((_, exercise, best) in entries) {
            val key = recordKey(exercise, best.kind)
            val held = bests[key]
            if (held == null || best beats held) bests[key] = best
        }
    }
    return records
}
