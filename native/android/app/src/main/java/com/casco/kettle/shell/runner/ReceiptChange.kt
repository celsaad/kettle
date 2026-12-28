package com.casco.kettle.shell.runner

import androidx.compose.runtime.Composable
import com.casco.kettle.domain.ExerciseAgainstLast
import com.casco.kettle.domain.RecordKind
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.shell.i18n.Strings
import com.casco.kettle.shell.i18n.timeText
import com.casco.kettle.shell.progress.Readings
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.format_seconds
import com.casco.kettle.ui.res.session_complete_faster
import com.casco.kettle.ui.res.session_complete_firstTime
import com.casco.kettle.ui.res.session_complete_same
import com.casco.kettle.ui.res.session_complete_slower
import kotlin.math.abs
import kotlin.math.roundToLong

// The receipt's change since last time (#416), shown and spoken.

/**
 * The change as shown, "▲ 2.5 kg", "▲ 3 reps" at a weight that held, "Same" or "First time", and as
 * spoken, where the drawn arrow is the signed change instead ("+2.5 kg"). Both null for interval work or
 * a last time on another measure. A loaded distance whose load held says its time, "3 s faster" (#669).
 */
@Suppress("CyclomaticComplexMethod") // one branch per kind of change, read in order of precedence
@Composable
internal fun changeTexts(
    row: ExerciseAgainstLast,
    readings: Readings?,
    strings: Strings,
): Pair<String?, String?> {
    val change = row.change
    val reps = row.repsChange?.takeIf { it != 0L }?.toDouble()
    // Decided on what's printed, so 61.2 kg against 135 lb can't read "▲ 0 lb". A moved load is the
    // change, as for a lift, ahead of a loaded distance's time.
    val loadMoved =
        if (change != null && readings != null && readings.reading(abs(change)) != readings.reading(0.0)) {
            signed(change, readings)
        } else {
            null
        }
    val timeChange = row.timeChange
    val same = strings.getString(Res.string.session_complete_same)
    return when {
        row.firstTime -> {
            strings.getString(Res.string.session_complete_firstTime).let { it to it }
        }

        loadMoved != null -> {
            loadMoved
        }

        timeChange != null -> {
            val time = timeChange.roundToLong().takeIf { it != 0L }
            (time?.let { strings.timeChangeText(it) } ?: same).let { it to it }
        }

        change == null || readings == null -> {
            null to null
        }

        // Reps take no units; the argument is only the constructor's.
        reps != null -> {
            signed(reps, Readings(RecordKind.MostReps, UnitSystem.METRIC))
        }

        else -> {
            same to same
        }
    }
}

/** "▲ 2.5 kg" drawn, "+2.5 kg" said, as Getting stronger and Exercise detail write them. */
@Composable
private fun signed(
    change: Double,
    readings: Readings,
): Pair<String, String> = readings.change(change) to readings.delta(change)

/** "3 s faster", "1:15 slower": seconds alone under a minute, as the plan's receipt reads (#669). */
private fun Strings.timeChangeText(seconds: Long): String {
    val magnitude = abs(seconds)
    val time =
        if (magnitude <
            SECONDS_PER_MINUTE
        ) {
            getString(Res.string.format_seconds, "$magnitude")
        } else {
            timeText(magnitude.toDouble())
        }
    return getString(if (seconds < 0) Res.string.session_complete_faster else Res.string.session_complete_slower, time)
}

private const val SECONDS_PER_MINUTE = 60L
