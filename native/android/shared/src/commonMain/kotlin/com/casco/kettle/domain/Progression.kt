package com.casco.kettle.domain

// "Try 53.5 lb" (#410): the next load for double progression, suggested only, never applied.

/**
 * The load to try on [step]: last session's working load plus a step, once last session logged at
 * least [plannedSets] sets and the first [plannedSets] of them all reached the top of the rep range.
 * Null when there's nothing to suggest: no range (no top to reach), too few sets or one short of the top, a bodyweight
 * session, no finished session to go on, or a program week that sets this exercise's load itself
 * ([loadsSetByProgram]), which wins over a suggestion.
 *
 * [plannedSets] is the count the session was planned with, not the step's live `setTotal`, which the
 * Sets −/+ rewrites: today's edits mustn't decide whether last session counted. A week that plans more
 * sets than last session logged hides Try for that week, which is fair: a heavier prescription isn't
 * the moment to add load as well.
 *
 * A session's working load is the heaviest of its first [plannedSets] sets, for the base and the step
 * alike, so ramp-up and back-off sets don't pull the two apart, and a set added past the plan (#724)
 * neither hides Try nor lifts it: a top single after two 12s at 20 kg still means 20 kg reached the
 * top. The step is [learnedStepKg], else the smallest jump the equipment has in [units].
 * [priorSessions] newest first, as `previousSetFor` takes them.
 */
fun progressionLoadKg(
    step: RunnerStep.Reps,
    priorSessions: List<Session>,
    units: UnitSystem,
    loadsSetByProgram: Set<String> = emptySet(),
    plannedSets: Long = step.setTotal,
): Double? {
    val top = step.targetRepsMax
    val logged = setEntries(priorSessions, step.exerciseId).toList()
    // Last time as "Last time" reads it: a hold there, after a type change, leaves Try nothing to go on.
    // So does a session that logged a hold before reps of the same exercise, as "Last time" reads it too.
    val last = logged.firstOrNull() as? SessionEntry.Reps
    val entries = logged.filterIsInstance<SessionEntry.Reps>()
    // Only the sets today plans, as the aim reads them (#724): a set added past them last session, a
    // finisher of 6 after three 12s, mustn't leave the step with neither Try nor an aim.
    val reachedTop =
        top != null &&
            last != null &&
            plannedSets > 0 &&
            last.sets.size >= plannedSets &&
            last.planned(plannedSets).all { it.reps >= top }
    val lastKg = last?.let { workingLoad(it, plannedSets) }?.takeIf { it > 0 }
    if (step.exerciseId in loadsSetByProgram || !reachedTop || lastKg == null) return null
    val learned = learnedStepKg(entries.mapNotNull { workingLoad(it, plannedSets) })
    return lastKg + (learned ?: fromDisplayWeight(weightStep(units), units))
}

/**
 * The user's own last progression jump, from working [loads] newest first: the newest session that
 * set a new high over every session before it, less that earlier best. Getting back to a load after a
 * deload isn't a new high, so it teaches nothing, and nor do runs at the same load. Null with none.
 * One walk, oldest first, keeping the best so far.
 */
internal fun learnedStepKg(loads: List<Double>): Double? {
    var best: Double? = null
    var step: Double? = null
    for (load in loads.asReversed()) {
        val before = best
        if (before != null && load > before) step = load - before
        if (before == null || load > before) best = load
    }
    return step
}

/**
 * [suggestedKg] as Try offers it: only above the load on screen, compared as the user reads them, in
 * [units]. Compared in kilograms, a 53.5 lb typed on the pad and a Try of 53.5 lb can differ by the
 * pound conversion's rounding, which would leave Try showing next to the load it names.
 */
fun offeredLoadKg(
    suggestedKg: Double?,
    onScreenKg: Double,
    units: UnitSystem,
): Double? = suggestedKg?.takeIf { toDisplayWeight(it, units) > toDisplayWeight(onScreenKg, units) }

/** What the rep half of double progression has for a set (#714): a rep to aim for, or nothing more to add. */
sealed interface RepProgression {
    /** One more rep than last time on this set, the weakest one. */
    data class Aim(
        val reps: Long,
    ) : RepProgression

    /**
     * Every set reached the top of the range last session, with no load to add: a bodyweight exercise
     * is ready for something harder: the exercise's ladder `next:` (#715) where it has one, else Swap.
     */
    data object ReadyToProgress : RepProgression
}

/**
 * The rep half of double progression for [step]: the set that logged the fewest reps last session aims
 * for one more, the later one on a tie. Every other set aims at what it did, so the total rises by one
 * rep a session, and none goes past the top of the range: the step's own, a program week's if it sets
 * one. With every set at the top there's no aim. A weighted exercise is Try's then
 * ([progressionLoadKg]), and a bodyweight one is [RepProgression.ReadyToProgress]. Bodyweight is read
 * from the log, as Try reads it: last session's sets carried no load, whatever the exercise's config.
 *
 * Null as well in a circuit, with no range to climb, with no finished session to go on, or when that
 * session logged fewer than [plannedSets], counted as [progressionLoadKg] counts it: the plan's sets,
 * not today's Sets −/+.
 */
fun repProgression(
    step: RunnerStep.Reps,
    priorSessions: List<Session>,
    plannedSets: Long = step.setTotal,
): RepProgression? {
    // A circuit member moves by its last round (#478), which this would contradict.
    val top = step.targetRepsMax?.takeIf { step.circuit == null }
    // Only the sets today plans: a set added past them last session has no set today to aim.
    val sets = lastPlannedSets(priorSessions, step.exerciseId, plannedSets, SessionEntry.Reps::sets)
    if (top == null || sets == null) return null
    val fewest = sets.minOf { it.reps }
    return when {
        // At the top, a load to add is Try's; with none, there are no reps left to aim for either.
        fewest >= top -> {
            RepProgression.ReadyToProgress.takeIf { sets.all { (it.weightKg ?: 0.0) <= 0 } }
        }

        // A tie goes to the later set: fatigue is what holds it down, so it's the one with room to climb.
        sets.indexOfLast { it.reps == fewest }.toLong() == step.setIndex - 1 -> {
            RepProgression.Aim(fewest + 1)
        }

        else -> {
            null
        }
    }
}

/** The sets today plans of a session's entry, the first [plannedSets]: what Try and the aim both read (#724). */
private fun SessionEntry.Reps.planned(plannedSets: Long): List<RepsSetLog> = sets.take(plannedSets.toInt())

/** The heaviest of an entry's planned sets: the load it worked at. Null for a bodyweight entry. */
private fun workingLoad(
    entry: SessionEntry.Reps,
    plannedSets: Long,
): Double? = entry.planned(plannedSets).mapNotNull { it.weightKg }.maxOrNull()

/**
 * A hold ready for the next rung of its ladder (#732): last session logged at least [plannedSets] holds,
 * and the first [plannedSets] of them each held to the top, less [HOLD_TOP_TOLERANCE_SEC]. The top is
 * where the hold ends by itself, `hold_sec_max` on a range and `hold_sec_min` on a fixed target. That
 * is unlike reps, where a fixed target readies nothing: a rep target can be beaten, but a targeted hold
 * stops at its target, so holding it on every set is as far as the exercise goes. Holds carry no load,
 * so there's no Try to give way to, and no aim either: there's nothing to add past the end.
 *
 * False with no top (a max-effort hold, which Done ends), in a circuit, as [repProgression] is, with no
 * finished session to go on, or when that session logged fewer than [plannedSets].
 */
fun holdReadyToProgress(
    step: RunnerStep.Hold,
    priorSessions: List<Session>,
    plannedSets: Long = step.setTotal,
): Boolean {
    val top = step.holdEndSec?.takeIf { step.circuit == null }
    val sets = lastPlannedSets(priorSessions, step.exerciseId, plannedSets, SessionEntry.TimedHold::sets)
    return top != null && sets != null && sets.all { it.holdSec >= top - HOLD_TOP_TOLERANCE_SEC }
}

/**
 * How far short of its top a hold may log and still count as reaching it: a hold that ends itself logs
 * the clock's own reading, which can land a frame under the end. Anything more is a hold dropped early.
 */
private const val HOLD_TOP_TOLERANCE_SEC = 0.5

/**
 * The first [plannedSets] sets of last session's entry for [exerciseId], read by [sets]: the session
 * "Last time" reads ([setEntries]), which the aim and the ready-to-progress cue judge by (#724). Null
 * with no such entry, one of another type (a type change leaves nothing to go on), one that logged
 * fewer than [plannedSets] or none at all, or no planned sets: an empty list would read as every set
 * at the top.
 */
private inline fun <reified E : SessionEntry, S> lastPlannedSets(
    sessions: List<Session>,
    exerciseId: String,
    plannedSets: Long,
    sets: (E) -> List<S>,
): List<S>? =
    (setEntries(sessions, exerciseId).firstOrNull() as? E)
        ?.takeIf { plannedSets > 0 }
        ?.let(sets)
        ?.takeIf { it.isNotEmpty() && it.size >= plannedSets }
        ?.take(plannedSets.toInt())
