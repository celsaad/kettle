package com.casco.kettle.domain

// "Last time" on the set row and the live PR marker beside it (§3.3 of #294's inventory), from
// `previousSetFor` and `personalBestFor`. Both read the log as it stood when the session started,
// `SessionLog.logged`, never the live one, which would answer "last time" with the set finished two minutes
// ago.

/** One set of a previously logged entry, as data: the weight can't be text until it is in display units. */
sealed interface PreviousSet {
    data class Reps(
        val reps: Long,
        val weightKg: Double?,
    ) : PreviousSet

    data class Hold(
        val holdSec: Double,
    ) : PreviousSet

    /** A loaded distance's best set last time, at the distance that entry logged (#669). */
    data class LoadedDistance(
        val weightKg: Double?,
        val durationSec: Double,
        val distanceMeters: Double,
    ) : PreviousSet
}

/** Null for a kind never logged: "no best yet" is not "a best of nothing". */
data class PersonalBest(
    val heaviestSetKg: Double?,
    val mostReps: Double?,
    val longestHoldSec: Double?,
)

/**
 * What [exerciseId]'s set [setIndex] was the last time it was trained, newest first, skipping
 * unfinished sessions. A shorter entry falls back to its last set. Only reps and holds have sets to show.
 */
fun previousSetFor(
    sessions: List<Session>,
    exerciseId: String,
    setIndex: Long,
): PreviousSet? {
    val entry = setEntries(sessions, exerciseId).firstOrNull()
    val at = (setIndex - 1).toInt()
    return when (entry) {
        is SessionEntry.Reps -> {
            (entry.sets.getOrNull(at) ?: entry.sets.lastOrNull())?.let {
                PreviousSet.Reps(it.reps, it.weightKg)
            }
        }

        is SessionEntry.TimedHold -> {
            (
                entry.sets.getOrNull(
                    at,
                ) ?: entry.sets.lastOrNull()
            )?.let { PreviousSet.Hold(it.holdSec) }
        }

        else -> {
            null
        }
    }
}

/**
 * [exerciseId]'s set-by-set entries, newest first, one per finished session that logged it as reps or
 * a hold: the sessions "Last time" reads ([previousSetFor]), and the ones Try and the aim read too, so
 * after a type change the two can't read different sessions (#724).
 */
internal fun setEntries(
    sessions: List<Session>,
    exerciseId: String,
): Sequence<SessionEntry> =
    sessions
        .asSequence()
        .filter { it.endedAt != null }
        .mapNotNull { session ->
            session.entries.firstOrNull {
                it.exercise == exerciseId && (it is SessionEntry.Reps || it is SessionEntry.TimedHold)
            }
        }

/**
 * [exerciseId]'s AMRAP or for time the last time it was run, for the pace line's "last time 7 · 16 kg"
 * (#417, #650): the newest finished session that logged one, as [previousSetFor] reads its sets.
 */
fun previousIntervalEntry(
    sessions: List<Session>,
    exerciseId: String,
): SessionEntry? =
    sessions
        .asSequence()
        .filter { it.endedAt != null }
        .flatMap { it.entries }
        .firstOrNull { it.exercise == exerciseId && (it is SessionEntry.Amrap || it is SessionEntry.ForTime) }

/**
 * [exerciseId]'s loaded distance the last time it was trained: the newest finished session's entry, read
 * as its best set, heaviest then fastest ([entryBest]), rather than the set with today's number, since a
 * race station has one set and a training block's sets change load from set to set.
 */
fun previousLoadedDistance(
    sessions: List<Session>,
    exerciseId: String,
): PreviousSet.LoadedDistance? =
    sessions
        .asSequence()
        .filter { it.endedAt != null }
        .flatMap { it.entries }
        .filterIsInstance<SessionEntry.LoadedDistance>()
        .firstOrNull { it.exercise == exerciseId }
        ?.let { entryBest(it)?.loadedDistance }
        ?.let { PreviousSet.LoadedDistance(it.weightKg, it.durationSec, it.distanceMeters) }

/** [exerciseId]'s best ever, by the rules the completion screen's records use: [entryBest], finished sessions only. */
fun personalBestFor(
    sessions: List<Session>,
    exerciseId: String,
): PersonalBest {
    val bests =
        sessions
            .filter { it.endedAt != null }
            .flatMap { it.entries }
            .filter { it.exercise == exerciseId }
            .mapNotNull(::entryBest)
    val best = { kind: RecordKind -> bests.filter { it.kind == kind }.maxOfOrNull { it.value } }
    return PersonalBest(best(RecordKind.HeaviestSet), best(RecordKind.MostReps), best(RecordKind.LongestHold))
}

/** "Last time" for the step on screen, matched on its set number; null off a reps or hold step. */
fun previousSet(
    snapshot: RunnerSnapshot,
    priorSessions: List<Session>,
): PreviousSet? =
    when (val step = snapshot.step) {
        is RunnerStep.Reps, is RunnerStep.Hold -> {
            previousSetFor(
                priorSessions,
                step.exerciseId,
                step.setIndex,
            )
        }

        is RunnerStep.LoadedDistance -> {
            previousLoadedDistance(priorSessions, step.exerciseId)
        }

        else -> {
            null
        }
    }

/**
 * Whether what's on screen at [now] beats everything ever logged for the exercise: prospective,
 * strictly greater, and raised by this member's own sets so far, so three sets at a new top weight
 * mark only the first. Nothing to beat is no record. Bodyweight competes on reps, loaded on load.
 */
fun beatsPersonalBest(
    state: RunnerState,
    priorSessions: List<Session>,
    now: Long,
): Boolean {
    val step = state.snapshot.step
    val inputs = state.snapshot.inputs
    val best = (step as? WorkStep)?.let { personalBestFor(priorSessions, it.exerciseId) }
    val logged = step?.let { state.memberEntry(it.memberKey) }
    // The session's own sets set a bar too, even with no history, so a heavier second set
    // of a first-ever session marks.
    val beats = { value: Double, best: Double?, own: List<Double> ->
        listOfNotNull(best, own.maxOrNull()).maxOrNull()?.let { value > it } ?: false
    }
    return when {
        best == null -> {
            false
        }

        step is RunnerStep.LoadedDistance -> {
            beatsLoadedDistanceBest(state, step, priorSessions, now)
        }

        step is RunnerStep.Hold -> {
            val holds = (logged as? SessionEntry.TimedHold)?.sets.orEmpty().map { it.holdSec }
            beats(elapsedSec(state.snapshot.clock, now).toDouble(), best.longestHoldSec, holds)
        }

        step !is RunnerStep.Reps -> {
            false
        }

        inputs.weightKg > 0 -> {
            val loads =
                (logged as? SessionEntry.Reps)?.sets.orEmpty().mapNotNull {
                    it.weightKg?.takeIf { kg ->
                        kg > 0
                    }
                }
            beats(inputs.weightKg, best.heaviestSetKg, loads)
        }

        else -> {
            val reps =
                (logged as? SessionEntry.Reps)
                    ?.sets
                    .orEmpty()
                    .filter {
                        (it.weightKg ?: 0.0) <= 0
                    }.map { it.reps.toDouble() }
            beats(inputs.reps.toDouble(), best.mostReps, reps)
        }
    }
}

/**
 * Whether the set on screen, were Done tapped now, would rank above every loaded distance ever logged for
 * the exercise and this member's own sets so far, by [entryBest]'s order with no rule of its own: the
 * distance, then the load, then the faster time. So it marks while the clock is still under the time to
 * beat, and goes out once it isn't. Nothing to beat is no record.
 */
private fun beatsLoadedDistanceBest(
    state: RunnerState,
    step: RunnerStep.LoadedDistance,
    priorSessions: List<Session>,
    now: Long,
): Boolean {
    val history =
        priorSessions
            .filter { it.endedAt != null }
            .flatMap { it.entries }
            .filter { it.exercise == step.exerciseId }
    val own = listOfNotNull(state.memberEntry(step.memberKey))
    val held =
        (history + own)
            .mapNotNull(::entryBest)
            .filter { it.kind == RecordKind.LoadedDistance }
            .reduceOrNull { held, best -> if (best beats held) best else held } ?: return false
    val set =
        LoadedDistanceSetLog(elapsedSec(state.snapshot.clock, now).toDouble(), state.snapshot.inputs.weightKg, 0.0)
    val candidate = entryBest(SessionEntry.LoadedDistance(step.exerciseId, step.distanceMeters, listOf(set)))
    return candidate != null && candidate beats held
}
