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
    val reader = SchemaReader()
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
 * and the later ones renumbered, a week moved or duplicated over, a day renamed, a lone day labelled A
 * as a second is added. [draft] is the one [saved] was built from, entry for entry, and an entry's key
 * is its index in [existing] when it came from there ([programDraftOf]); a key past those is a new
 * slot, a duplicate's copy included, which no session was logged against. A slot that went has no
 * move: its sessions keep their pair, and the nearest-slot fallback finds them a place.
 */
fun slotMoves(
    existing: Program,
    draft: ProgramDraft,
    saved: Program,
): Map<Slot, Slot> =
    draft.weeks
        .zip(saved.weeks)
        .mapNotNull { (entry, week) -> existing.weeks.getOrNull(entry.key)?.let { Slot.of(it) to Slot.of(week) } }
        .filter { (from, to) -> from != to }
        .toMap()

/**
 * This session moved with its slot, or null where [moves] don't touch it: it wasn't logged against
 * program [programId], or not against a slot that moved.
 */
fun Session.reslotted(
    programId: String,
    moves: Map<Slot, Slot>,
): Session? {
    val to = programWeek?.let { moves[Slot(it, programDay)] }?.takeIf { program == programId }
    return to?.let { copy(programWeek = it.week, programDay = it.day) }
}

/**
 * The runner's own session moved with its slot and written ([RunnerCommand.Reslot]), or unchanged
 * where [command] doesn't touch it. Here rather than beside the other commands, being the slot's.
 */
internal fun reslot(
    state: RunnerState,
    command: RunnerCommand.Reslot,
): RunnerTransition {
    val moved = state.session.reslotted(command.programId, command.moves) ?: return unchanged(state)
    return RunnerTransition(state.copy(session = moved), listOf(RunnerEffect.WriteSession(moved)))
}
