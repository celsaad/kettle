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
 *
 * Null too for a file whose tree is past writing back ([isWritable], [dumpLoadedYaml]), which the caller sets aside.
 */
fun repairLibrary(text: String): LibraryRepair? =
    // A syntax error, not an out-of-range value, leaves no document to walk.
    (loadYaml(text) as? YamlLoad.Loaded)?.let(::repairLoaded)

private fun repairLoaded(loaded: YamlLoad.Loaded): LibraryRepair? {
    var document = loaded.value
    val reader = loaded.reader()
    val nothingToRepair = document == null || reader.result(reader.library(document)) is ParseResult.Ok
    // Before the clamps too, not only the dump: each copies the maps on its way down, unknown keys
    // included, so an exercise repaired at every alias to it is a whole copy at each.
    if (nothingToRepair || !isWritable(document)) return null

    // After the ceilings, so an EMOM is clamped against the `total_minutes` they already repaired.
    val ceilings = reader.ceilings
    ceilings.forEach { (path, ceiling) -> document = withValue(document, path, ceiling) }
    val emoms = emomClamps(document)
    emoms.forEach { (path, minutes) -> document = withValue(document, path, minutes) }
    // Last, so two week numbers a ceiling clamped into one week are labelled apart too.
    val slots = labelledSlots(document)
    if (slots != null) document = slots.document

    return if (ceilings.isEmpty() && emoms.isEmpty() && slots == null) {
        null
    } else {
        dumpLoadedYaml(document)?.let { LibraryRepair(it, slots?.moves.orEmpty()) }
    }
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
