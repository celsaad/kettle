package com.casco.kettle.domain

// What a reps set opens on, from last time: the reps capped at the top of the range and the load floored at the
// target, so the counter starts at what the user did rather than at the bottom of the range. The
// reasoning, and the double-progression reset, are in docs/decisions.md ("Last time" on the set row).

/**
 * What the engine reads besides its own state. [priorSessions] is the log as it stood when the session
 * started; the running one has no end, which [previousSetFor] skips. [units] decides whether a load
 * went up as the user reads it, and [loadsSetByProgram] is the plan's. The default is no history,
 * which seeds every set from its target.
 */
data class RunnerContext(
    val priorSessions: List<Session> = emptyList(),
    val units: UnitSystem = UnitSystem.METRIC,
    val loadsSetByProgram: Set<String> = emptySet(),
)

/**
 * The load [step] opens on, first match wins: the member's last set logged today, which the user may
 * have just changed by hand; the program week's own load; last time's load for this set floored at the
 * target, so raising the target in the library always takes; the target. Null with none of them.
 */
fun RunnerState.openingLoadKg(
    step: RunnerStep.Reps,
    context: RunnerContext = RunnerContext(),
): Double? {
    val today = (memberEntry(step.memberKey) as? SessionEntry.Reps)?.sets?.lastOrNull()?.weightKg
    return when {
        today != null -> today
        step.exerciseId in context.loadsSetByProgram -> step.targetWeightKg
        else -> listOfNotNull(lastTimeSet(step, context)?.weightKg, step.targetWeightKg).maxOrNull()
    }
}

/**
 * The load a loaded-distance set opens on, first match wins: the load on screen when it follows this
 * member's own set or rest, which is the last set's carried, or what the rest screen's "Next set's load"
 * changed it to; the member's last set today; the program week's own load; last time's best set's load
 * floored at the target; the target. Null with none of them, which is no load.
 */
fun RunnerState.openingLoadedDistanceLoadKg(
    step: RunnerStep.LoadedDistance,
    context: RunnerContext = RunnerContext(),
): Double? {
    val logged = (memberEntry(step.memberKey) as? SessionEntry.LoadedDistance)?.sets.orEmpty()
    val before = snapshot.steps.getOrNull(snapshot.stepIndex - 1)
    val carried = snapshot.inputs.weightKg.takeIf { logged.isNotEmpty() && before?.memberKey == step.memberKey }
    val today = logged.lastOrNull()?.weightKg
    return when {
        carried != null -> {
            carried.takeIf { it > 0.0 }
        }

        today != null -> {
            today
        }

        step.exerciseId in context.loadsSetByProgram -> {
            step.targetWeightKg
        }

        else -> {
            val last = previousLoadedDistance(context.priorSessions, step.exerciseId)?.weightKg
            listOfNotNull(last, step.targetWeightKg).maxOrNull()
        }
    }
}

/** An AMRAP or a for time: the intervals with a load, which a weight stepper sets (#672). */
val RunnerStep.Interval.carriesLoad: Boolean
    get() = variant == IntervalVariant.AMRAP || variant == IntervalVariant.FOR_TIME

/**
 * The load an AMRAP or for time opens on, as a reps set's does: the program week's own load, else last
 * time's floored at the target. Null off those two, and with neither a target nor a last time.
 */
fun RunnerState.openingIntervalLoadKg(
    step: RunnerStep.Interval,
    context: RunnerContext = RunnerContext(),
): Double? =
    when {
        !step.carriesLoad -> {
            null
        }

        step.exerciseId in context.loadsSetByProgram -> {
            step.targetWeightKg
        }

        else -> {
            listOfNotNull(
                previousIntervalLoadKg(context.priorSessions, step.exerciseId),
                step.targetWeightKg,
            ).maxOrNull()
        }
    }

/**
 * The load [exerciseId]'s AMRAP or for time was last done with: the newest finished session's, none
 * when that one carried none, rather than an older run's.
 */
fun previousIntervalLoadKg(
    sessions: List<Session>,
    exerciseId: String,
): Double? =
    when (val last = previousIntervalEntry(sessions, exerciseId)) {
        is SessionEntry.Amrap -> last.weightKg
        is SessionEntry.ForTime -> last.weightKg
        else -> null
    }

/**
 * The reps [step] opens on at [loadKg]: last time's for this set ([repsFromLastTime]), or the bottom of
 * the range when there's no last time or the load is heavier than last time's for this set. That reset
 * is double progression's: reach the top, add load, start again from the bottom. Heavier is compared
 * as the user reads it, so a load typed in pounds isn't heavier than itself by the kilogram rounding;
 * bodyweight counts as no load.
 */
fun openingReps(
    step: RunnerStep.Reps,
    loadKg: Double?,
    context: RunnerContext = RunnerContext(),
): Long {
    val last = lastTimeSet(step, context) ?: return step.targetReps
    val heavier =
        toDisplayWeight(loadKg ?: 0.0, context.units) > toDisplayWeight(last.weightKg ?: 0.0, context.units)
    return if (heavier) step.targetReps else repsFromLastTime(step, last.reps)
}

/**
 * Last time's [reps] as a set opens on them: capped at the top of [step]'s range, but not raised to its
 * bottom (#714), so a set below the range climbs a rep at a time towards it, as its aim does, and Log
 * set tapped as it stands never records reps that weren't done. A fixed target is a range of one, and
 * opens on it whatever last time logged.
 */
fun repsFromLastTime(
    step: RunnerStep.Reps,
    reps: Long,
): Long = step.targetRepsMax?.let { reps.coerceAtMost(maxOf(step.targetReps, it)) } ?: step.targetReps

private fun lastTimeSet(
    step: RunnerStep.Reps,
    context: RunnerContext,
): PreviousSet.Reps? = previousSetFor(context.priorSessions, step.exerciseId, step.setIndex) as? PreviousSet.Reps
