package com.casco.kettle.shell.history

import androidx.compose.runtime.Composable
import com.casco.kettle.domain.EntryResult
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.domain.jsNumber
import com.casco.kettle.domain.toDisplayWeight
import com.casco.kettle.shell.i18n.timeText
import com.casco.kettle.shell.i18n.weightText
import com.casco.kettle.ui.i18n.pluralText
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.format_interval
import com.casco.kettle.ui.res.format_interval_zero
import com.casco.kettle.ui.res.format_intervalsWithReps
import com.casco.kettle.ui.res.format_listSeparator
import com.casco.kettle.ui.res.format_loadedReps
import com.casco.kettle.ui.res.format_loadedSet
import com.casco.kettle.ui.res.format_metres
import com.casco.kettle.ui.res.format_rep
import com.casco.kettle.ui.res.format_rep_zero
import com.casco.kettle.ui.res.format_repsList
import com.casco.kettle.ui.res.format_round
import com.casco.kettle.ui.res.format_round_zero
import com.casco.kettle.ui.res.format_roundsPlusReps
import com.casco.kettle.ui.res.format_timeAtLoad
import com.casco.kettle.ui.res.format_unfinished
import org.jetbrains.compose.resources.stringResource

/**
 * What one logged entry put up, in the reader's words. Numbers print as the RN app printed them, so a
 * 52.5s hold reads "52.5" and a whole one has no ".0". A load is in [units], as every weight the
 * reader sees is.
 */
@Composable
fun entryResultText(
    result: EntryResult,
    units: UnitSystem,
): String =
    when (result) {
        is EntryResult.Holds -> {
            result.holdSecs.joinToString(" · ") { timeText(it) }
        }

        is EntryResult.Reps -> {
            repsText(result, units)
        }

        is EntryResult.Rounds -> {
            withLoad(roundsText(result.rounds, result.extraReps), result.weightKg, units)
        }

        // "9:42 · 43 kg" finished; "2 rounds + 14 reps · unfinished" capped, the marker last (#650).
        is EntryResult.ForTime -> {
            if (result.finished) {
                withLoad(timeText(result.elapsedSec), result.weightKg, units)
            } else {
                withLoad(roundsText(result.rounds, result.extraReps), result.weightKg, units) +
                    SEPARATOR + stringResource(Res.string.format_unfinished)
            }
        }

        is EntryResult.Intervals -> {
            val intervals = pluralText(Res.plurals.format_interval, Res.string.format_interval_zero, result.intervals)
            result.totalReps?.let { stringResource(Res.string.format_intervalsWithReps, intervals, reps(it)) }
                ?: intervals
        }

        is EntryResult.LoadedDistance -> {
            loadedDistanceText(result, units)
        }

        is EntryResult.Cardio -> {
            listOfNotNull(
                result.durationSec?.let { timeText(it) },
                result.distanceMeters?.let { stringResource(Res.string.format_metres, jsNumber(it)) },
            ).joinToString(" · ")
        }

        is EntryResult.Rest -> {
            timeText(result.restTakenSec)
        }
    }

/**
 * Unloaded sets as RN's "12 · 12 · 10 reps"; one load across every set as the board's "48.5 lb · 12, 12, 10".
 * Loads that differ, or a set without one among loaded sets, go set by set, "8 × 60 kg · 6 reps", since a
 * single load in front would claim a weight some sets didn't carry.
 *
 * A load of 0 is no load, as records count it (`Records.kt`): the session editor saves a typed "0" as one.
 * Loads are compared as the reader sees them, so 22.7 kg from the runner and "50" lb typed in the editor
 * both read "50 lb" and share one load in front rather than going set by set.
 */
@Composable
private fun repsText(
    result: EntryResult.Reps,
    units: UnitSystem,
): String {
    val loads = result.weightsKg.map { kg -> kg?.takeIf { it > 0 } }
    val shown = loads.map { kg -> kg?.let { toDisplayWeight(it, units) } }.distinct()
    val load = loads.firstOrNull().takeIf { shown.singleOrNull() != null }
    return when {
        shown.all { it == null } -> {
            stringResource(Res.string.format_repsList, result.reps.joinToString(" · "))
        }

        load != null -> {
            val list = result.reps.joinToString(stringResource(Res.string.format_listSeparator))
            stringResource(Res.string.format_loadedReps, list, weightText(load, units))
        }

        else -> {
            result.reps
                .zip(loads) { count, kg ->
                    kg?.let { stringResource(Res.string.format_loadedSet, "$count", weightText(it, units)) }
                        ?: reps(count)
                }.joinToString(SEPARATOR)
        }
    }
}

/**
 * "50 m · 152 kg · 0:41 · 0:43" with one load across every set, "50 m · 0:41 · 0:43" with none, and
 * set by set, "50 m · 0:41 at 152 kg · 0:43 at 160 kg", when the loads differ, as [repsText] goes.
 */
@Composable
private fun loadedDistanceText(
    result: EntryResult.LoadedDistance,
    units: UnitSystem,
): String {
    val distance = stringResource(Res.string.format_metres, jsNumber(result.distanceMeters))
    val loads = result.weightsKg.map { kg -> kg?.takeIf { it > 0 } }
    val shown = loads.map { kg -> kg?.let { toDisplayWeight(it, units) } }.distinct()
    val load = loads.firstOrNull().takeIf { shown.singleOrNull() != null }
    val times = result.durationsSec.map { timeText(it) }
    val sets =
        when {
            shown.all { it == null } -> {
                times
            }

            load != null -> {
                listOf(weightText(load, units)) + times
            }

            else -> {
                times.zip(loads) { time, kg ->
                    kg?.let { stringResource(Res.string.format_timeAtLoad, time, weightText(it, units)) }
                        ?: time
                }
            }
        }
    return (listOf(distance) + sets).joinToString(SEPARATOR)
}

/** "7 rounds", or "7 rounds + 3 reps": truthy, as RN's, so no extra reps and 0 both read as the rounds alone. */
@Composable
private fun roundsText(
    count: Long,
    extraReps: Long?,
): String {
    val rounds = pluralText(Res.plurals.format_round, Res.string.format_round_zero, count.toInt())
    val extra = extraReps?.takeIf { it != 0L } ?: return rounds
    return stringResource(Res.string.format_roundsPlusReps, reps(extra), rounds)
}

/** [text] with " · 16 kg" after it when a load was carried; a 0 is none, as records count it. */
@Composable
private fun withLoad(
    text: String,
    kg: Double?,
    units: UnitSystem,
): String = kg?.takeIf { it > 0 }?.let { text + SEPARATOR + weightText(it, units) } ?: text

private const val SEPARATOR = " · "

@Composable
private fun reps(count: Long) = pluralText(Res.plurals.format_rep, Res.string.format_rep_zero, count.toInt())
