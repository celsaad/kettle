package com.casco.kettle.domain

/** What a "start this" on Home's card starts: a bare workout, or one program slot with its overrides. */
sealed interface SessionParams {
    data class Workout(
        val workoutId: String,
    ) : SessionParams

    data class ProgramSlot(
        val programId: String,
        val week: Long,
        val day: String?,
    ) : SessionParams
}

/**
 * What Home queues up, as RN's `NextUpView`, which went with RN Home
 * (#235). Two classes because a rest day has no workout and nothing to start, and the card is the one
 * place that must not get that wrong. The week's fields are structured, so the card composes the
 * label; [Queued.weekDay] and the notes are user data and render verbatim.
 */
sealed interface NextUp {
    val weekDay: String?
    val weekNotes: String?

    /** Where the slot shown sits in its program, which Today's program row and strip read (#412). */
    val position: ProgramPosition?

    /**
     * [exercises] is the whole library's, with the week's overrides applied. [position] is null for a
     * workout of the day, which no program put there.
     */
    data class Queued(
        val workout: Workout,
        val exercises: List<Exercise>,
        val weekNumber: Long?,
        override val weekDay: String?,
        override val weekNotes: String?,
        val sessionParams: SessionParams,
        override val position: ProgramPosition? = null,
    ) : NextUp

    /**
     * [skipTo] is the next slot that runs something, the card's "train anyway", and [skipToWorkout] its
     * workout's name, null when that workout is gone. [position] is the rest slot shown, not [skipTo]'s.
     */
    data class Rest(
        val weekNumber: Long,
        override val weekDay: String?,
        override val weekNotes: String?,
        val skipTo: SessionParams.ProgramSlot?,
        override val position: ProgramPosition,
        val skipToWorkout: String?,
    ) : NextUp
}

/**
 * The slot after the one the newest session tracked against [program] ran, wrapping at the end; the
 * first slot when none did, and the first at or after its week when that slot is gone. Not a count
 * of sessions, which drifts the moment a week is redone or started out of turn from Program detail.
 * [sessions] is newest first.
 */
internal fun nextWeekAfter(
    program: Program,
    sessions: List<Session>,
): ProgramWeek {
    val weeks = rotation(program)
    return weeks[nextIndexAfter(weeks, program, sessions)]
}

/**
 * By week number, and within one the order the weeks were written: `day` is free text, so there is no
 * order to read out of it. Relies on `sortedBy` being stable, which is why it has no tiebreak; RN's
 * `localeCompare` one ran a calendar week alphabetically.
 */
fun rotation(program: Program): List<ProgramWeek> = program.weeks.sortedBy { it.week }

/**
 * The index into the program's rotation after its place, read as [ProgramPlaces.isPlace] reads it: the
 * newest of [sessions] whose slot still stands.
 */
internal fun nextIndexAfter(
    weeks: List<ProgramWeek>,
    program: Program,
    sessions: List<Session>,
): Int {
    val tracked = sessions.filter { it.program == program.id && it.programWeek != null }
    val lostWeek = tracked.firstOrNull()?.programWeek ?: return 0
    // The newest session whose slot still stands (#456): one deleted or renamed under the reader hands
    // the place back to the slot logged before it, so a lost day C after A and B carries on after B.
    val standing = tracked.firstNotNullOfOrNull { standingIndex(weeks, it) }
    // None standing, a hand-edited file say: the first slot at or after the week logged, rather than
    // over from Week 1. Past the end, the program wraps as a finished one does.
    return standing?.let { (it + 1) % weeks.size } ?: weeks.indexOfFirst { it.week >= lostWeek }.coerceAtLeast(0)
}

/** [session]'s slot's index in [weeks], or null once that (week, day) no longer stands. */
internal fun standingIndex(
    weeks: List<ProgramWeek>,
    session: Session,
): Int? =
    session.programWeek?.let { week ->
        weeks.indexOfFirst { it.week == week && it.day == session.programDay }.takeIf { it != -1 }
    }
