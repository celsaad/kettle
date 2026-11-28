package com.casco.kettle.domain

/**
 * A library file with every count past its ceiling clamped back to the ceiling, and every program slot
 * the slot rule refuses labelled ([labelledSlots]), as YAML, or null if there was nothing to repair or
 * nothing parseable to repair it in. It exists because the ceilings, and then the slot rule (#461),
 * turned files that used to parse into refusals, and a refused library is reseeded, so without this the
 * release that added either would have replaced the user's library with the starter one.
 *
 * Driven by the schema's own complaints ([SchemaReader.ceilings]), so a ceiling added later is
 * repaired without touching this. Only a value past a ceiling is repaired; a zero, a fraction or a
 * missing field was already invalid before the ceilings and is left for quarantine.
 *
 * The tree is rebuilt along each repaired path rather than edited in place, which leaves the
 * engine's own maps alone and gives the same result as TS's in-place edit: a value shared through an
 * alias is reported, and repaired, at every path it appears at.
 */
fun repairLibrary(text: String): String? {
    // A syntax error, not an out-of-range value, leaves no document to walk.
    var document = (loadYaml(text) as? YamlLoad.Loaded)?.value
    val reader = SchemaReader()
    if (document == null || reader.result(reader.library(document)) is ParseResult.Ok) return null

    // After the ceilings, so an EMOM is clamped against the `total_minutes` they already repaired.
    val ceilings = reader.ceilings
    ceilings.forEach { (path, ceiling) -> document = withValue(document, path, ceiling) }
    val emoms = emomClamps(document)
    emoms.forEach { (path, minutes) -> document = withValue(document, path, minutes) }
    // Last, so two week numbers a ceiling clamped into one week are labelled apart too.
    val slots = labelledSlots(document)
    if (slots != null) document = slots

    return if (ceilings.isEmpty() && emoms.isEmpty() && slots == null) null else dumpYaml(document)
}

/** [node] with [value] at [path], copying only the maps and lists on the way down. */
private fun withValue(
    node: Any?,
    path: Path,
    value: Double,
): Any? {
    if (path.isEmpty()) return value
    val key = path.first()
    val rest = path.drop(1)
    return when (node) {
        is Map<*, *> -> LinkedHashMap<Any?, Any?>(node).apply { put(key, withValue(node[key], rest, value)) }
        is List<*> -> node.toMutableList().apply { set(key as Int, withValue(node[key], rest, value)) }
        else -> node
    }
}

/**
 * The one ceiling [SchemaReader.ceilings] can't see: an EMOM's interval count is derived, so it is a
 * refinement with no maximum to read. Handled here, and deliberately the only such case. The interval
 * is what the user wrote down, so the block is shortened rather than the interval stretched.
 */
private fun emomClamps(document: Any?): List<Pair<Path, Double>> {
    val exercises = (document as? Map<*, *>)?.get("exercises") as? List<*> ?: return emptyList()
    return exercises.mapIndexedNotNull { index, exercise ->
        clampedMinutes(exercise)?.let { listOf("exercises", index, "config", "total_minutes") to it }
    }
}

private fun clampedMinutes(exercise: Any?): Double? {
    val fields = exercise as? Map<*, *>
    val config = fields?.get("config") as? Map<*, *>
    val intervalSec = (config?.get("interval_sec") as? Number)?.toDouble()
    val totalMinutes = (config?.get("total_minutes") as? Number)?.toDouble()
    return when {
        fields?.get("type") != ExerciseType.Emom.yamlName || intervalSec == null || totalMinutes == null -> {
            null
        }

        intervalSec <= 0 -> {
            null
        }

        // Written as "at most", as TS writes it: a NaN count is never at most anything, so it is clamped.
        emomIntervalCount(intervalSec, totalMinutes) <= MAX_ROUNDS -> {
            null
        }

        // Checked against the same helper rather than trusted: this inverts a floored division, and
        // the value it gives is the one the repaired file has to parse with.
        else -> {
            val minutes = intervalSec * MAX_ROUNDS / SECONDS_PER_MINUTE
            if (emomIntervalCount(intervalSec, minutes) > MAX_ROUNDS) {
                intervalSec * (MAX_ROUNDS - 1) / SECONDS_PER_MINUTE
            } else {
                minutes
            }
        }
    }
}

/**
 * [document] with the slot rule repaired, or null where it already held or can't be repaired here
 * (#461): in each week of two or more slots, a slot with no label, a blank one, or one an earlier slot
 * of the week already has, is labelled with the next letter free in its week, in slot order. Every
 * other slot keeps its label as written. A week whose labels aren't all text is left for the parse to
 * refuse, so a file the repair can't read right is quarantined rather than guessed at.
 *
 * Raw, like the ceilings' repair, so the rest of the file round-trips untouched.
 */
internal fun labelledSlots(document: Any?): Any? {
    val root = document as? Map<*, *>
    val programs = root?.get("programs") as? List<*> ?: return null
    var changed = false
    val repaired =
        programs.map { program ->
            labelledProgram(program)?.also { changed = true } ?: program
        }
    return if (changed) LinkedHashMap<Any?, Any?>(root).apply { put("programs", repaired) } else null
}

/** [program] with its weeks' slots labelled, or null where none needed it. */
private fun labelledProgram(program: Any?): Map<Any?, Any?>? {
    val fields = program as? Map<*, *>
    val weeks = (fields?.get("weeks") as? List<*>)?.toMutableList() ?: return null
    val groups =
        weeks.indices
            .filter { slotNumber(weeks[it]) != null }
            .groupBy { slotNumber(weeks[it]) }
            .values
            .filter { it.size > 1 }
    // Every group, not the first that needed it: `any` would stop there.
    val changed = groups.map { labelledWeek(weeks, it) }.contains(true)
    return if (changed) LinkedHashMap<Any?, Any?>(fields).apply { put("weeks", weeks) } else null
}

/** The slots at [group] in [weeks], one week's, labelled in place where the rule needs it; true if any was. */
private fun labelledWeek(
    weeks: MutableList<Any?>,
    group: List<Int>,
): Boolean {
    val labels = group.map { (weeks[it] as Map<*, *>)["day"] }
    // A day that is there and isn't text is the parse's to refuse, not this repair's to overwrite.
    if (labels.any { it != null && it !is String }) return false
    val taken = labels.mapNotNull { (it as String?)?.let(::jsTrim)?.ifEmpty { null } }.toMutableSet()
    val seen = mutableSetOf<String>()
    var changed = false
    group.forEach { index ->
        val label = ((weeks[index] as Map<*, *>)["day"] as String?)?.let(::jsTrim).orEmpty()
        if (label.isEmpty() || !seen.add(label)) {
            val letter = nextFreeLetter(taken)
            taken += letter
            seen += letter
            weeks[index] = LinkedHashMap<Any?, Any?>(weeks[index] as Map<*, *>).apply { put("day", letter) }
            changed = true
        }
    }
    return changed
}

/** The week a raw slot is in, as the rule compares it, or null where it isn't a slot with a number. */
private fun slotNumber(week: Any?): Double? = ((week as? Map<*, *>)?.get("week") as? Number)?.toDouble()?.plus(0.0)
