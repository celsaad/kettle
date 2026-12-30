package com.casco.kettle.domain

// What the program editor (#243) makes of its draft on Save, and what it does to the library: the
// library store's `saveProgram` and `deleteProgram`. The draft and its moves are `ProgramDraft.kt`'s.

/** Why Save refused, in the order RN checked. */
sealed interface ProgramProblem {
    data object NameRequired : ProgramProblem

    data object NoWeeks : ProgramProblem

    data object WeekNeedsWorkout : ProgramProblem

    /** Nothing but rest days, which could never queue anything, as the schema refuses it. */
    data object NoTrainingWeek : ProgramProblem

    /**
     * Week [week] holds more than one day and one of them has no label (#461): a session records
     * `week + day`, so in a week of two or more days that pair only names one if each has a label.
     */
    data class UnlabelledDay(
        val week: Long,
    ) : ProgramProblem

    /** Two weeks at `week + day`, the address a session records; [day] as Save would write it. */
    data class DuplicateWeek(
        val week: Long,
        val day: String?,
    ) : ProgramProblem

    /** A name with no letter or digit in it, which leaves nothing to make an id from. */
    data object NoId : ProgramProblem

    /** Another program already has this name, or the id it would make ([nameTakenBy]). */
    data class NameTaken(
        val existing: Program,
    ) : ProgramProblem
}

sealed interface ProgramSubmit {
    data class Built(
        val program: Program,
    ) : ProgramSubmit

    data class Refused(
        val problem: ProgramProblem,
    ) : ProgramSubmit
}

/**
 * What Save makes of [draft]. [existing] is the program being edited, null for a new one: it keeps its
 * id, since sessions record it and a rename would orphan them. A new program's id is its name's
 * [slugify]. [programs] are the library's, which a new name mustn't take ([nameTakenBy]).
 */
fun submitProgram(
    draft: ProgramDraft,
    existing: Program?,
    programs: List<Program>,
): ProgramSubmit {
    val weeks = draft.weeks.map { it.week.trimmed() }
    val problem =
        when {
            draft.name.isBlank() -> ProgramProblem.NameRequired
            weeks.isEmpty() -> ProgramProblem.NoWeeks
            weeks.any { it is ProgramWeek.Training && it.workoutId.isEmpty() } -> ProgramProblem.WeekNeedsWorkout
            weeks.none { it is ProgramWeek.Training } -> ProgramProblem.NoTrainingWeek
            else -> unlabelled(weeks) ?: duplicate(weeks)
        }
    val id = existing?.id ?: slugify(draft.name)
    val taken = nameTakenBy(draft.name, programs, existing, Program::id, Program::name)
    return when {
        problem != null -> ProgramSubmit.Refused(problem)
        id.isEmpty() -> ProgramSubmit.Refused(ProgramProblem.NoId)
        taken != null -> ProgramSubmit.Refused(ProgramProblem.NameTaken(taken))
        else -> ProgramSubmit.Built(Program(id, draft.name.trim(), weeks))
    }
}

/** The first week of two or more days with a day left unlabelled: the slot rule's first half (`ProgramSchema.kt`). */
private fun unlabelled(weeks: List<ProgramWeek>): ProgramProblem.UnlabelledDay? =
    weeks
        .groupBy { it.week }
        .entries
        .firstOrNull { (_, days) -> days.size > 1 && days.any { it.day == null } }
        ?.let { ProgramProblem.UnlabelledDay(it.key) }

private fun duplicate(weeks: List<ProgramWeek>): ProgramProblem.DuplicateWeek? {
    val seen = mutableSetOf<Pair<Long, String?>>()
    return weeks.firstOrNull { !seen.add(it.week to it.day) }?.let { ProgramProblem.DuplicateWeek(it.week, it.day) }
}

/**
 * The week as the file holds it: day and notes trimmed, and absent when blank. The day is trimmed as
 * the slot rule trims a label ([jsTrim]), so no label Save keeps is one the next parse calls blank.
 */
internal fun ProgramWeek.trimmed(): ProgramWeek =
    withShared(day = day?.let(::jsTrim)?.ifEmpty { null }, notes = notes?.trim()?.ifEmpty { null })

/** The library with [program] in it: in place of the one with its id, or else at the end. */
fun Library.withProgram(program: Program): Library = copy(programs = programs.upserting(program, Program::id))

/** The library without program [id]. Nothing in it points at a program, so nothing is left dangling. */
fun Library.withoutProgram(id: String): Library = copy(programs = programs.filterNot { it.id == id })
