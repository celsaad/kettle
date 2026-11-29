package com.casco.kettle.domain

/**
 * The slot rule's repair of a library on disk (#461), a part of [repairLibrary]: the [document] with
 * each refused slot labelled, and, per program id, the logged pair each relabelled slot had and the one
 * it has now ([moves]), for the launch to carry the log along by.
 */
internal class SlotRepair(
    val document: Any?,
    val moves: Map<String, Map<Slot, Slot?>>,
)

/**
 * [document] with the slot rule repaired, or null where it already held or can't be repaired here:
 * in each week of two or more slots, a slot with no label, a blank one, or one an earlier slot of the
 * week already has, is labelled with the next letter free in its week, in slot order. Every other slot
 * keeps its label as written. A week whose labels aren't all text is left for the parse to refuse, so
 * a file the repair can't read right is quarantined rather than guessed at.
 *
 * A relabelled slot's old pair is a move only where it named that slot alone in its week. A file that
 * parsed before the rule holds at most one unlabelled slot a week (an absent day and an empty one were
 * one pair), so the common case, a lone day left unlabelled beside a "Day 2", always moves. A label two
 * slots shared can't say which of them a session ran, and is left for the nearest-slot fallback.
 *
 * Raw, like the ceilings' repair, so the rest of the file round-trips untouched.
 */
internal fun labelledSlots(document: Any?): SlotRepair? {
    val root = document as? Map<*, *>
    val programs = root?.get("programs") as? List<*> ?: return null
    val moves = mutableMapOf<String, Map<Slot, Slot?>>()
    var changed = false
    val repaired =
        programs.map { program ->
            val programMoves = mutableMapOf<Slot, Slot?>()
            val labelled = labelledProgram(program, programMoves)
            ((program as? Map<*, *>)?.get("id") as? String)?.let { id ->
                if (programMoves.isNotEmpty()) moves[id] = programMoves
            }
            labelled?.also { changed = true } ?: program
        }
    return if (changed) {
        SlotRepair(LinkedHashMap<Any?, Any?>(root).apply { put("programs", repaired) }, moves)
    } else {
        null
    }
}

/** [program] with its weeks' slots labelled, or null where none needed it, each move added to [moves]. */
private fun labelledProgram(
    program: Any?,
    moves: MutableMap<Slot, Slot?>,
): Map<Any?, Any?>? {
    val fields = program as? Map<*, *>
    val weeks = (fields?.get("weeks") as? List<*>)?.toMutableList() ?: return null
    val groups =
        weeks.indices
            .filter { slotNumber(weeks[it]) != null }
            .groupBy { slotNumber(weeks[it]) }
            .values
            .filter { it.size > 1 }
    // Every group, not the first that needed it: `any` would stop there.
    val changed = groups.map { labelledWeek(weeks, it, moves) }.contains(true)
    return if (changed) LinkedHashMap<Any?, Any?>(fields).apply { put("weeks", weeks) } else null
}

/**
 * The slots at [group] in [weeks], one week's, labelled in place where the rule needs it, each one whose
 * old pair was its own added to [moves]; true if any was labelled.
 */
private fun labelledWeek(
    weeks: MutableList<Any?>,
    group: List<Int>,
    moves: MutableMap<Slot, Slot?>,
): Boolean {
    val labels = group.map { (weeks[it] as Map<*, *>)["day"] }
    // A day that is there and isn't text is the parse's to refuse, not this repair's to overwrite.
    if (labels.any { it != null && it !is String }) return false
    val taken = labels.mapNotNull { (it as String?)?.let(::jsTrim)?.ifEmpty { null } }.toMutableSet()
    val seen = mutableSetOf<String>()
    val week = slotNumber(weeks[group.first()])!!.toLong()
    var changed = false
    group.forEachIndexed { at, index ->
        val raw = labels[at] as String?
        val label = raw?.let(::jsTrim).orEmpty()
        if (label.isEmpty() || !seen.add(label)) {
            val letter = nextFreeLetter(taken)
            taken += letter
            seen += letter
            weeks[index] = LinkedHashMap<Any?, Any?>(weeks[index] as Map<*, *>).apply { put("day", letter) }
            changed = true
            if (labels.count { loggedAs(it as String?) == loggedAs(raw) } == 1) {
                loggedPairs(week, raw).forEach { moves[it] = Slot(week, letter) }
            }
        }
    }
    return changed
}

/** A day as the old pair compared it: an absent day and an empty one were the same slot. */
private fun loggedAs(day: String?): String = day.orEmpty()

/** The pairs a session logged against a slot labelled [day] could hold: both spellings of no label. */
private fun loggedPairs(
    week: Long,
    day: String?,
): List<Slot> = if (day.isNullOrEmpty()) listOf(Slot(week, null), Slot(week, "")) else listOf(Slot(week, day))

/** The week a raw slot is in, as the rule compares it, or null where it isn't a slot with a number. */
private fun slotNumber(week: Any?): Double? = ((week as? Map<*, *>)?.get("week") as? Number)?.toDouble()?.plus(0.0)
