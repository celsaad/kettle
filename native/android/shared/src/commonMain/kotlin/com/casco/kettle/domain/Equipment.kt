package com.casco.kettle.domain

// An exercise's equipment (#393): the items it needs at hand, as the file spells them. The vocabulary
// of known items is data, `content/equipment.json`, which the app reads; nothing here holds a copy,
// so the parser accepts any spelling and only matching against that list says which are known.

/**
 * What [value] matches a known item by: trimmed as the schema trims it, lowercased, and every space
 * and hyphen made `_`, so `Pull-up bar` and `pull_up_bar` are one item. No synonyms and no plurals:
 * `dumbbells` and `DB` are the user's own words, kept as written.
 */
fun equipmentMatchKey(value: String): String =
    trimEquipment(value)
        .lowercase()
        .map { if (it == ' ' || it == '-') '_' else it }
        .joinToString("")

/** The known item [value] is, or null where it's the user's own words: [known] is the vocabulary's keys. */
fun knownEquipment(
    value: String,
    known: Set<String>,
): String? = equipmentMatchKey(value).takeIf { it in known }

/** [items] with each later one that matches an earlier one dropped: the first spelling wins. */
internal fun distinctEquipment(items: List<String>): List<String> = items.distinctBy(::equipmentMatchKey)

/**
 * Everything [workout]'s exercises need, combined: each item once, matched as [equipmentMatchKey]
 * matches it and spelled as it first appears, in the order the workout first reaches it. A circuit's
 * first round visits every member in turn, so that order is its members' order. A workout's
 * equipment is never stored, only derived, so it can't disagree with its exercises'; a block naming
 * an exercise the library doesn't have contributes nothing.
 */
fun workoutEquipment(
    library: Library,
    workout: Workout,
): List<String> {
    val byId = library.exercises.associateBy { it.id }
    val inOrder =
        workout.blocks.flatMap { block ->
            when (block) {
                is WorkoutBlock.ExerciseBlock -> listOf(block.exerciseId)
                is WorkoutBlock.Circuit -> block.members.map { it.exerciseId }
            }
        }
    return distinctEquipment(inOrder.flatMap { byId[it]?.equipment.orEmpty() })
}

/** [value] trimmed as the format trims an item, JavaScript's way ([jsTrim]). */
internal fun trimEquipment(value: String): String = jsTrim(value)
