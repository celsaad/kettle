package com.casco.kettle.domain

// The exercise editor's equipment field (#395): what typing suggests, what an add stores, and the
// ceilings Save holds the list to. The form writes straight to the file, past the schema's reader, so
// the reader's ceilings are restated here rather than trusted to catch it.

/** Where a suggestion comes from, which its row says under the name. */
enum class EquipmentSource {
    /** The vocabulary's: stored as its key, shown in the reader's language. */
    Known,

    /** The user's own words, already on another exercise: stored as they spelled it there. */
    Yours,
}

/** One row under the field: [item] is what an add stores, the key for a known item. */
data class EquipmentSuggestion(
    val item: String,
    val source: EquipmentSource,
)

/** Why an add or a Save was refused: the schema's two ceilings, which the reader would refuse too. */
enum class EquipmentProblem { TooMany, TooLong }

/** What an add came to. */
sealed interface EquipmentAdd {
    /** The list with the item at its end. */
    data class Added(
        val equipment: List<String>,
    ) : EquipmentAdd

    /** Blank, or an item the list already has by [equipmentMatchKey]: nothing to add, and nothing to say. */
    data object Unchanged : EquipmentAdd

    data class Refused(
        val problem: EquipmentProblem,
    ) : EquipmentAdd
}

/**
 * The user's own items across [library]'s exercises: every item the vocabulary ([known]'s keys) doesn't
 * match, each once and spelled as it first appears, so suggesting one keeps the file to one spelling.
 */
fun ownEquipment(
    library: Library,
    known: Set<String>,
): List<String> =
    distinctEquipment(library.exercises.flatMap { it.equipment }.filter { knownEquipment(it, known) == null })

/**
 * The rows typing [query] shows: the user's own items ([own]) and the vocabulary ([known], key to its
 * name in the reader's language) ranked by [rankByName] against what the reader sees, so a Portuguese
 * name finds the item its key stores. Within a tier the user's own come first, since they're the words
 * this user writes. Anything [current] already has is left out, and nothing shows before a word is typed.
 */
fun equipmentSuggestions(
    query: String,
    known: Map<String, String>,
    own: List<String>,
    current: List<String>,
    limit: Int = MAX_SUGGESTIONS,
): List<EquipmentSuggestion> {
    if (wordsOf(query).isEmpty()) return emptyList()
    val have = current.map(::equipmentMatchKey).toSet()
    val candidates =
        own.map { EquipmentSuggestion(it, EquipmentSource.Yours) } +
            known.keys.map { EquipmentSuggestion(it, EquipmentSource.Known) }
    val shown = { suggestion: EquipmentSuggestion -> known[suggestion.item] ?: suggestion.item }
    return rankByName(candidates.filter { equipmentMatchKey(it.item) !in have }, query, shown).take(limit)
}

/**
 * [typed] added to [current]: as the vocabulary's key where it matches a key or that item's name in the
 * reader's language ([known], key to name), so "Dumbbell" and Portuguese "Halter" both store
 * `dumbbell`; as the existing spelling where it matches one of the user's [own]; otherwise as typed,
 * trimmed. Already on the list once resolved, it does nothing, so "Halter" beside `dumbbell` isn't a
 * second row reading the same. A line break, which a paste can carry into a one-line field, is read as
 * a space: an item is one line, and the schema would refuse it. Refused over [MAX_EQUIPMENT_ITEMS]
 * items or [MAX_EQUIPMENT_LENGTH] characters, counted in code points as the schema counts them.
 */
fun addEquipment(
    current: List<String>,
    typed: String,
    known: Map<String, String>,
    own: List<String>,
): EquipmentAdd {
    val text = trimEquipment(typed.map { if (it in LINE_BREAKS) ' ' else it }.joinToString(""))
    val item = resolveEquipment(text, known, own)
    val key = equipmentMatchKey(item)
    return when {
        text.isEmpty() || current.any { equipmentMatchKey(it) == key } -> EquipmentAdd.Unchanged
        current.size >= MAX_EQUIPMENT_ITEMS -> EquipmentAdd.Refused(EquipmentProblem.TooMany)
        codePoints(item).size > MAX_EQUIPMENT_LENGTH -> EquipmentAdd.Refused(EquipmentProblem.TooLong)
        else -> EquipmentAdd.Added(current + item)
    }
}

/**
 * What [text] stores as: a known item's key, by its key or its name in the reader's language ([known]),
 * else the user's own spelling from [own], else [text] itself.
 */
fun resolveEquipment(
    text: String,
    known: Map<String, String>,
    own: List<String>,
): String {
    val key = equipmentMatchKey(text)
    return knownEquipment(text, known.keys)
        ?: known.entries.firstOrNull { equipmentMatchKey(it.value) == key }?.key
        ?: own.firstOrNull { equipmentMatchKey(it) == key }
        ?: text
}

/**
 * Whether Save may write [equipment]: what the add refuses, asked again of the whole list, since Save is
 * the one door to the file and a draft can arrive by any path.
 */
fun validateEquipment(equipment: List<String>): EquipmentProblem? =
    when {
        equipment.size > MAX_EQUIPMENT_ITEMS -> EquipmentProblem.TooMany
        equipment.any { codePoints(trimEquipment(it)).size > MAX_EQUIPMENT_LENGTH } -> EquipmentProblem.TooLong
        else -> null
    }

/** Enough rows to find an item by, few enough that the field stays in sight above them. */
private const val MAX_SUGGESTIONS = 5
