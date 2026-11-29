package com.casco.kettle.domain

import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * A program's place in the log, read once for every screen that shows it (#611): Today's card, Program
 * detail, Programs, Workouts, the receipt and History's Start again. They used to read it in two copies,
 * which disagreed (#581). [sessions] is newest first, as every training view reads the log, and [now]
 * and [zone] are the caller's, so the rest-day rule is testable without faking a clock.
 *
 * The active program is the program of the newest session run under any, placed or not (#569): an
 * unplaced session, one whose slot a Save removed (#461), still says which program is being followed.
 * When that program is gone, it is the library's first.
 */
class ProgramPlaces(
    library: Library,
    private val sessions: List<Session>,
    now: Instant,
    zone: TimeZone,
) {
    private val active: Program? = activeProgram(library, sessions)

    private val place: Session? =
        active?.let { program ->
            val weeks = rotation(program)
            sessions.firstOrNull { it.program == program.id && standingIndex(weeks, it) != null }
        }

    /**
     * Home's card: the next slot of the active program, or a library workout when there is no program to
     * follow or its slot names a workout that is gone. Null only for a library with no workouts.
     *
     * A rest day clears itself by calendar days in [zone], since nothing about one is logged: the day you
     * train, the rest slot after it is next; the next day it is the rest day itself; the day after it is
     * spent. With `R` rest slots in a row, `restsServed = max(0, daysSince(lastSession) - 1)`, and the card
     * shows rest slot `restsServed + 1` until that reaches `R`. A persisted "rested" flag was RN's rejected
     * alternative; the card's [NextUp.Rest.skipTo] is the way out when this disagrees with the user's week.
     */
    val nextUp: NextUp? = nextUp(library, active, sessions, now, zone)

    /**
     * Where the card's slot sits in the active program, rests already served and all: what "Active,
     * week 3" and "In your program" read. Null without a program running, or when its next slot names a
     * workout that is gone.
     */
    val today: ProgramPosition? get() = nextUp?.position

    /**
     * Where [program] stands, by the rule Today's strip follows (#412): position, not completion. For the
     * program Today runs it is [today], so the two never name different next slots; for any other, the
     * slot after the one its newest standing session ran. Null for a program with no weeks.
     */
    fun position(program: Program): ProgramPosition? {
        if (program.weeks.isEmpty()) return null
        return today?.takeIf { it.program.id == program.id }
            ?: ProgramPosition(program, nextIndexAfter(rotation(program), program, sessions))
    }

    /**
     * Whether [session] is the one the active program's place is read from: its newest session whose
     * slot still stands (#456), as [nextIndexAfter] reads it, so a session whose day was since removed
     * hands the place to the one before it. Start again on this row alone may run its slot, since
     * repeating it moves nothing.
     *
     * Not [lastTracked], the rest-day anchor, which is the newest session with any week, standing or
     * not: the two answer different questions, and merging them would move either the place or the
     * rest-day count.
     */
    fun isPlace(session: Session): Boolean = place?.id == session.id
}

private fun nextUp(
    library: Library,
    active: Program?,
    sessions: List<Session>,
    now: Instant,
    zone: TimeZone,
): NextUp? {
    val program = active?.takeIf { it.weeks.isNotEmpty() } ?: return workoutOfTheDay(library, now)
    val weeks = rotation(program)
    val start = nextIndexAfter(weeks, program, sessions)
    val restRun = restRunLength(weeks, start)
    return restOwed(library, program, weeks, start, restRun, lastTracked(program, sessions), now, zone)
        ?: queued(program, (start + restRun) % weeks.size, library)
        ?: workoutOfTheDay(library, now)
}

/**
 * The rest slot still owed of the [restRun] from [start], or null once they are spent. No [last]
 * session means no anchor, so a leading rest day shows until something is logged. An unreadable
 * `startedAt` serves no rests either, as RN's NaN arithmetic fell through to the workout.
 */
@Suppress("LongParameterList") // The rule's own inputs; bundling them would only rename them.
private fun restOwed(
    library: Library,
    program: Program,
    weeks: List<ProgramWeek>,
    start: Int,
    restRun: Int,
    last: Session?,
    now: Instant,
    zone: TimeZone,
): NextUp.Rest? {
    if (restRun == 0) return null
    val training = weeks[(start + restRun) % weeks.size].takeIf { restRun < weeks.size }
    // Whole calendar days in [zone], so a DST day of 23 or 25 hours still counts as one.
    val today = now.toLocalDateTime(zone).date
    val daysSince =
        last?.let {
            it
                .startedInstant()
                ?.toLocalDateTime(zone)
                ?.date
                ?.daysUntil(today)
        }
    val restsServed = if (last == null) 0 else daysSince?.let { maxOf(0, it - 1) }
    val owed = training == null || (restsServed != null && restsServed < restRun)
    val index = (start + minOf(restsServed ?: 0, restRun - 1)) % weeks.size
    val rest = weeks[index]
    return if (!owed) {
        null
    } else {
        NextUp.Rest(
            rest.week,
            rest.day,
            rest.notes,
            training?.let { SessionParams.ProgramSlot(program.id, it.week, it.day) },
            ProgramPosition(program, index),
            // Named by the same resolver that would start it.
            training?.let { resolveWorkoutForWeek(program, it.week, library, it.day)?.workout?.name },
        )
    }
}

/** The slot at [index] queued with its overrides, or null when its workout is gone. */
private fun queued(
    program: Program,
    index: Int,
    library: Library,
): NextUp.Queued? {
    val target = rotation(program)[index]
    return resolveWorkoutForWeek(program, target.week, library, target.day)?.let {
        NextUp.Queued(
            it.workout,
            it.exercises,
            target.week,
            target.day,
            target.notes,
            SessionParams.ProgramSlot(program.id, target.week, target.day),
            ProgramPosition(program, index),
        )
    }
}

/**
 * Picked by the UTC day rather than at random, so it holds still across recompositions within a day
 * instead of flickering. The seam for a smarter pick one day.
 */
private fun workoutOfTheDay(
    library: Library,
    now: Instant,
): NextUp? {
    if (library.workouts.isEmpty()) return null
    val workout = library.workouts[now.toEpochMilliseconds().floorDiv(MILLIS_PER_DAY).mod(library.workouts.size)]
    return NextUp.Queued(workout, library.exercises, null, null, null, SessionParams.Workout(workout.id))
}

/** The program of the newest session run under one, else the library's first. */
private fun activeProgram(
    library: Library,
    sessions: List<Session>,
): Program? {
    val last = sessions.firstOrNull { it.program != null }?.program
    return library.programs.firstOrNull { it.id == last } ?: library.programs.firstOrNull()
}

/**
 * The newest session placed in [program], the rest-day anchor; not [ProgramPlaces.isPlace]'s session,
 * which must also still stand. A known gap, named rather than closed (#461): an unplaced session, one
 * whose slot a Save removed, is skipped, so right after a week is deleted the rest-day count runs from
 * the older session still placed rather than from the one trained last.
 */
private fun lastTracked(
    program: Program,
    sessions: List<Session>,
): Session? = sessions.firstOrNull { it.program == program.id && it.programWeek != null }

/** Rest slots in a row from [start], wrapping, capped at the length so an all-rest program can't spin. */
private fun restRunLength(
    weeks: List<ProgramWeek>,
    start: Int,
): Int {
    var run = 0
    while (run < weeks.size && weeks[(start + run) % weeks.size] is ProgramWeek.RestDay) run += 1
    return run
}

private const val MILLIS_PER_DAY = 86_400_000L
