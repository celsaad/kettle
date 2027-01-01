package com.casco.kettle.domain

// A program slot's identity (#461): its `(week, day)`, the pair a logged session records and Today,
// Program detail and the runner resolve by exact match. The slot rule that keeps the pair unambiguous
// is `ProgramSchema.kt`'s and the launch's repair of a file that breaks it `Repair.kt`'s
// (`labelledSlots`); this is what the rule's other ends share: Import's message, the letters, and the
// program editor's Save, which carries the log along when an edit moves a slot. Not done, on purpose:
// a stable slot id or a positional index, and an import rewriting the log, which can't tell a renamed
// slot from a replaced one.

/** One slot of a program, as a session records it: the week number and the day label, verbatim. */
data class Slot(
    val week: Long,
    val day: String?,
) {
    companion object {
        fun of(week: ProgramWeek): Slot = Slot(week.week, week.day)
    }
}

/**
 * A slot the slot rule refuses: in program [programId], a week [week] that holds more than one slot,
 * where this one has no day label ([day] null) or repeats [day]. The program id is the file's own,
 * possibly empty where the file left it empty.
 */
data class SlotClash(
    val programId: String,
    val week: Long,
    val day: String?,
)

/**
 * The first slot [text] is refused for, where the slot rule is all it is refused for; null otherwise,
 * and for text that isn't YAML. Import's message: the schema's refusal names a path, and this names
 * the week and the day. A file refused for more than the rule keeps the schema's whole list instead,
 * so whoever fixes it sees everything at once rather than the rule first and the rest after.
 */
fun librarySlotClash(text: String): SlotClash? {
    val loaded = loadYaml(text) as? YamlLoad.Loaded ?: return null
    val reader = loaded.reader()
    reader.library(loaded.value)
    return reader.slotClashes.firstOrNull()?.takeIf { reader.onlySlotClashes }
}

/**
 * The letter a repaired or a newly split slot is labelled with: `A` for 0 through `Z`, then `AA`, `AB`
 * and on, as a spreadsheet counts columns. Letters rather than a word, since a label is user data and
 * never translated, so the repair can't write one in any language.
 */
internal fun slotLetter(index: Int): String {
    var n = index
    var letters = ""
    do {
        letters = ('A' + n % LETTERS) + letters
        n = n / LETTERS - 1
    } while (n >= 0)
    return letters
}

/** The first of A, B, C… not in [taken]. */
fun nextFreeLetter(taken: Set<String>): String = generateSequence(0) { it + 1 }.map(::slotLetter).first { it !in taken }

/** Whether [label] is one [slotLetter] writes, `A` to `Z`: a week already labelled so goes on in letters. */
internal fun isSlotLetter(label: String?): Boolean = label != null && label.length == 1 && label[0] in 'A'..'Z'

private const val LETTERS = 26

/**
 * Where Save moved each of [existing]'s slots, for the slots whose `(week, day)` changed: a week deleted
 * and the later ones renumbered, a week moved or duplicated over (the weeks after a duplicate shift up,
 * and their sessions with them), a day renamed, a lone day labelled A as a second is added. A slot Save
 * removed, a week's or a day's, maps to null: its sessions are unplaced (#461), whether or not another
 * slot takes its pair, so "remove A, rename B to A" doesn't hand A's sessions to the old B.
 *
 * [draft] is the one [saved] was built from, entry for entry, and an entry's key is its index in
 * [existing] when it came from there ([programDraftOf]); a key past those is a new slot, a duplicate's
 * copy included, which no session was logged against.
 */
fun slotMoves(
    existing: Program,
    draft: ProgramDraft,
    saved: Program,
): Map<Slot, Slot?> {
    val kept = draft.weeks.zip(saved.weeks).associate { (entry, week) -> entry.key to Slot.of(week) }
    return existing.weeks
        .mapIndexed { index, week -> Slot.of(week) to kept[index] }
        .filter { (from, to) -> from != to }
        .toMap()
}

/**
 * This session moved with its slot, or null where [moves] don't touch it: it wasn't logged against
 * program [programId], or not against a slot that moved. A slot that went unplaces it: its week and
 * day go, its program stays, so History keeps it under the program and Today places nothing by it.
 */
fun Session.reslotted(
    programId: String,
    moves: Map<Slot, Slot?>,
): Session? {
    val from = programWeek?.let { Slot(it, programDay) }
    if (program != programId || from == null || from !in moves) return null
    val to = moves[from]
    return copy(programWeek = to?.week, programDay = to?.day)
}

/**
 * The program editor saved [moves] to program [programId]'s slots: what the runner is told, so the
 * session it holds moves with its slot as the log's finished ones do. Sent to the runner rather than
 * written to the file, which the service would write back over with the next set. Not one of the
 * engine's [RunnerCommand]s: it touches no step, only what the session records about its slot.
 */
data class Reslot(
    val programId: String,
    val moves: Map<Slot, Slot?>,
)

/**
 * The runner's own session moved with its slot, and written, or unchanged where [reslot] doesn't touch
 * it. Past the engine's `settled`: nothing about the step changed, and the snapshot's `updatedAt` is
 * the last thing the user did, which a recovered Finish stamps as the end, so it is left as it was.
 */
fun reslotRunner(
    state: RunnerState,
    reslot: Reslot,
): RunnerTransition {
    val moved = state.session.reslotted(reslot.programId, reslot.moves)
    return if (moved == null || state.finished) {
        RunnerTransition(state, emptyList())
    } else {
        RunnerTransition(state.copy(session = moved), listOf(RunnerEffect.WriteSession(moved)))
    }
}
