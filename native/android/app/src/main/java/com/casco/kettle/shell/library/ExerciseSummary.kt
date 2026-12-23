package com.casco.kettle.shell.library

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.casco.kettle.domain.ExerciseConfig
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.domain.jsNumber
import com.casco.kettle.domain.toDisplayWeight
import com.casco.kettle.shell.R
import com.casco.kettle.shell.i18n.pluralText
import com.casco.kettle.shell.i18n.timeRange
import com.casco.kettle.shell.i18n.timeText
import com.casco.kettle.shell.i18n.weightUnit

/**
 * An exercise's target in one line, its weight in the reader's [units]. Zeros read as absent, so a 0 kg
 * target and a 0 m distance say nothing.
 *
 * A Composable here rather than a `:shared` selector with conformance cases: the words come from the
 * locale bundles, so only which string and which numbers can drift, and its readers, Exercise detail
 * and a block's targets, share this one copy.
 */
@Composable
fun exerciseSummary(
    config: ExerciseConfig,
    units: UnitSystem,
): String =
    when (config) {
        is ExerciseConfig.Hiit -> {
            stringResource(R.string.summary_hiit, timeText(config.restSec), config.rounds, timeText(config.workSec))
        }

        is ExerciseConfig.Reps -> {
            repsSummary(config, units)
        }

        is ExerciseConfig.TimedHold -> {
            holdSummary(config)
        }

        is ExerciseConfig.LoadedDistance -> {
            loadedDistanceSummary(config, units, withRest = true)
        }

        is ExerciseConfig.Emom -> {
            stringResource(R.string.summary_emom, timeText(config.intervalSec), jsNumber(config.totalMinutes))
        }

        is ExerciseConfig.Amrap -> {
            stringResource(R.string.summary_amrap, timeText(config.timeCapSec)) +
                weightSuffix(config.targetWeightKg, units)
        }

        // "3 rounds · 12:00 cap", or the rounds alone uncapped (#652).
        is ExerciseConfig.ForTime -> {
            listOfNotNull(
                pluralText(R.plurals.format_round, R.string.format_round_zero, config.rounds.toInt()),
                config.timeCapSec?.let { stringResource(R.string.summary_amrap, timeText(it)) },
            ).joinToString(" · ") + weightSuffix(config.targetWeightKg, units)
        }

        is ExerciseConfig.Cardio -> {
            cardioSummary(config)
        }

        is ExerciseConfig.Rest -> {
            timeText(config.durationSec)
        }
    }

/**
 * Library's row (#413): the summary without the rest between sets, as the board draws it, "4 × 8–12 ·
 * 48.5 lb". Rest belongs to the exercise's detail; HIIT keeps its own, which is its interval rather than
 * a pause between sets.
 */
@Composable
internal fun exerciseTarget(
    config: ExerciseConfig,
    units: UnitSystem,
): String =
    when (config) {
        // Placeholders are numbered alphabetically: reps, sets, weight; hold, sets.
        is ExerciseConfig.Reps -> {
            stringResource(
                R.string.library_targetReps,
                rangeLabel(config.targetRepsMin.toDouble(), config.targetRepsMax?.toDouble()),
                config.sets,
                weightSuffix(config.targetWeightKg, units),
            )
        }

        is ExerciseConfig.TimedHold -> {
            config.holdSecMin?.let {
                stringResource(
                    R.string.library_targetHold,
                    timeRange(it, config.holdSecMax),
                    config.sets,
                )
            }
                ?: stringResource(R.string.library_targetHoldOpen, config.sets)
        }

        is ExerciseConfig.LoadedDistance -> {
            loadedDistanceSummary(config, units, withRest = false)
        }

        else -> {
            exerciseSummary(config, units)
        }
    }

/** " · 20 kg" in the reader's [units], or nothing for no weight: also the Home preview's (#280). */
@Composable
internal fun weightSuffix(
    kg: Double?,
    units: UnitSystem,
): String =
    if (kg == null || kg == 0.0) {
        ""
    } else {
        stringResource(
            R.string.summary_repsWeight,
            stringResource(weightUnit(units)),
            jsNumber(toDisplayWeight(kg, units)),
        )
    }

@Composable
private fun repsSummary(
    config: ExerciseConfig.Reps,
    units: UnitSystem,
): String {
    val weight = weightSuffix(config.targetWeightKg, units)
    return stringResource(
        R.string.summary_reps,
        rangeLabel(config.targetRepsMin.toDouble(), config.targetRepsMax?.toDouble()),
        timeText(config.restSec),
        config.sets,
        weight,
    )
}

@Composable
private fun holdSummary(config: ExerciseConfig.TimedHold): String {
    val min = config.holdSecMin
    // A max-effort hold has no duration to show, and "3 × " is what the shared string reads without one.
    return if (min == null) {
        stringResource(R.string.summary_holdOpen, timeText(config.restSec), config.sets)
    } else {
        stringResource(R.string.summary_hold, timeRange(min, config.holdSecMax), timeText(config.restSec), config.sets)
    }
}

/**
 * "4 × 50 m · 152 kg · rest 1:30", the load only when there is one, and the rest only [withRest]. A
 * single set with no rest is "50 m · 152 kg", so a race station doesn't read "1 × 50 m · rest 0:00" (#676).
 */
@Composable
private fun loadedDistanceSummary(
    config: ExerciseConfig.LoadedDistance,
    units: UnitSystem,
    withRest: Boolean,
): String {
    val distance = stringResource(R.string.format_metres, jsNumber(config.distanceMeters))
    val weight = weightSuffix(config.targetWeightKg, units)
    return when {
        config.sets == 1L && config.restSec == 0.0 -> {
            distance + weight
        }

        withRest -> {
            stringResource(
                R.string.summary_loadedDistance,
                distance,
                timeText(config.restSec),
                config.sets,
                weight,
            )
        }

        else -> {
            stringResource(R.string.library_targetLoadedDistance, distance, config.sets, weight)
        }
    }
}

@Composable
private fun cardioSummary(config: ExerciseConfig.Cardio): String {
    val meters = config.distanceMeters
    return if (meters != null && meters != 0.0) {
        stringResource(R.string.summary_cardioDistance, jsNumber(meters))
    } else {
        timeText(config.durationSec ?: 0.0)
    }
}

internal fun rangeLabel(
    min: Double,
    max: Double?,
): String = if (max == null || max == 0.0) jsNumber(min) else "${jsNumber(min)}–${jsNumber(max)}"
