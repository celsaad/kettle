package com.casco.kettle.domain

// A loaded distance's two readers, its library config and its logged entry (map #664), beside the
// readers they're called from: ExerciseSchema.kt and SessionSchema.kt hold one reader per type each,
// and the ninth type tipped both over detekt's function count.

/** `distance_meters`, `sets` and `rest_sec` required; `target_weight` optional, in kilograms. */
internal fun SchemaReader.loadedDistanceConfig(fields: Fields): ExerciseConfig? {
    val distanceMeters = fields.required("distance_meters", positive)
    val sets = fields.required("sets", countUpTo(MAX_SETS))
    val restSec = fields.required("rest_sec", nonNegative)
    val targetWeightKg = fields.optional("target_weight", nonNegative)
    return if (distanceMeters != null && sets != null && restSec != null) {
        ExerciseConfig.LoadedDistance(distanceMeters, sets, restSec, targetWeightKg)
    } else {
        null
    }
}

/** A zero distance or a set at 0 s is read, not refused: it's zero work, which the writers drop. */
internal fun SchemaReader.loadedDistanceLog(
    fields: Fields,
    exercise: String?,
): SessionEntry? {
    val distanceMeters = fields.required("distance_meters", nonNegative)
    val sets =
        fields.required("sets") { v, p ->
            list(v, p) { item, at ->
                fields(item, at)?.let { set ->
                    val durationSec = set.required("duration_sec", nonNegative)
                    val weight = set.optional("weight", nonNegative)
                    val restTakenSec = set.required("rest_taken_sec", nonNegative)
                    if (durationSec != null && restTakenSec != null) {
                        LoadedDistanceSetLog(durationSec, weight, restTakenSec)
                    } else {
                        null
                    }
                }
            }
        }
    return if (exercise != null && distanceMeters != null && sets != null) {
        SessionEntry.LoadedDistance(exercise, distanceMeters, sets)
    } else {
        null
    }
}
