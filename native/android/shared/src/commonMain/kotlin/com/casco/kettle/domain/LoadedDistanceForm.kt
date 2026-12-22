package com.casco.kettle.domain

// A loaded distance's part of History's editor (#677): the distance it holds once, above its rows, and
// its rows of a time and a load. Apart from SessionEntryForm.kt so that file keeps to the row shape
// every other type shares.

/**
 * The fields [entry] holds once, above its rows rather than on each: a loaded distance's distance,
 * which the entry stores once while its sets each log a time and a load (#677). Empty for the rest.
 */
fun entryLevelFields(entry: SessionEntry): List<EntryField> =
    if (entry is SessionEntry.LoadedDistance) listOf(EntryField.EntryDistance) else emptyList()

/** [entry]'s [entryLevelFields] as the form shows them. */
fun entryLevelValues(entry: SessionEntry): Map<EntryField, String> =
    if (entry is SessionEntry.LoadedDistance) {
        mapOf(
            EntryField.EntryDistance to jsNumber(entry.distanceMeters),
        )
    } else {
        emptyMap()
    }

/** The first problem in what [entry] holds once, its [entryLevelFields]: a loaded distance's distance. */
fun entryLevelProblem(
    entry: SessionEntry,
    entryValues: Map<EntryField, String>,
): EntryProblem? = entryLevelFields(entry).firstNotNullOfOrNull { fieldProblem(it, entryValues[it]?.trim().orEmpty()) }

/** A loaded distance's sets as rows: each a time and a load, the load converted to [system]. */
internal fun loadedDistanceForms(
    entry: SessionEntry.LoadedDistance,
    system: UnitSystem,
): List<SetForm> =
    entry.sets.map { set ->
        SetForm(
            mapOf(
                EntryField.Elapsed to jsNumber(set.durationSec),
                EntryField.Load to set.weightKg?.let { jsNumber(toDisplayWeight(it, system)) }.orEmpty(),
            ),
            set.restTakenSec,
            set.weightKg,
        )
    }

/** [forms] and the entry-level [entryValues] back into [exercise]'s logged entry. */
internal fun loadedDistanceEntry(
    exercise: String,
    forms: List<SetForm>,
    system: UnitSystem,
    entryValues: Map<EntryField, String>,
): SessionEntry.LoadedDistance {
    val sets =
        forms.map {
            LoadedDistanceSetLog(
                durationSec = it.optionalNumber(EntryField.Elapsed) ?: 0.0,
                weightKg = it.loadKg(system),
                restTakenSec = it.restTakenSec,
            )
        }
    val distance = entryValues[EntryField.EntryDistance]?.trim()?.let(::jsNumberOrNull) ?: 0.0
    return SessionEntry.LoadedDistance(exercise, distance, sets)
}

/** The load, back in kilograms: the stored value itself while the field still shows it, against drift. */
internal fun SetForm.loadKg(system: UnitSystem): Double? {
    val entered = optionalNumber(EntryField.Load) ?: return null
    val stored = weightKg
    return if (stored != null &&
        entered == toDisplayWeight(stored, system)
    ) {
        stored
    } else {
        fromDisplayWeight(entered, system)
    }
}
