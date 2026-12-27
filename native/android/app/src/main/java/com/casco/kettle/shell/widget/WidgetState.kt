package com.casco.kettle.shell.widget

import android.util.Log
import com.casco.kettle.domain.NextUp
import com.casco.kettle.domain.ProgramPlaces
import com.casco.kettle.domain.SessionParams
import com.casco.kettle.domain.workoutEquipment
import com.casco.kettle.shell.files.StoredFiles
import com.casco.kettle.shell.i18n.equipmentTextBlocking
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * What the home-screen widget says (#703): Today's Next up, or why there is none. Names and days
 * are the user's as the file has them; the widget words the rest as it draws.
 */
sealed interface WidgetState {
    /**
     * [weekNumber] is null for a workout of the day, which no program put there. [equipment] is already in the
     * reader's language: `Res` can't be read as Glance draws.
     */
    data class Queued(
        val workout: String,
        val weekNumber: Long?,
        val weekDay: String?,
        val equipment: List<String>,
        val start: SessionParams,
    ) : WidgetState

    data class Rest(
        val weekNumber: Long,
        val weekDay: String?,
    ) : WidgetState

    /** A library with nothing to queue. */
    data object NoWorkouts : WidgetState

    /** No library to read: nothing is known, so nothing is claimed, the last thing shown included. */
    data object Unreadable : WidgetState
}

/**
 * [files] as the widget shows them at [now]: read afresh each time, so there is no earlier answer to fall
 * back on. [ProgramPlaces] works out the slot, as it does for Today. An unreadable log is an empty one, as
 * it is there (`readSessionLog`).
 *
 * Never throws: what it threw would reach the launcher as a broken widget.
 */
@Suppress("TooGenericExceptionCaught") // Whatever it is, the launcher mustn't be the one to hear of it.
fun widgetState(
    files: StoredFiles,
    now: Instant,
    zone: TimeZone,
): WidgetState =
    try {
        files.library()?.let { library ->
            when (val next = ProgramPlaces(library, files.sessionLog().logged, now, zone).nextUp) {
                null -> {
                    WidgetState.NoWorkouts
                }

                is NextUp.Rest -> {
                    WidgetState.Rest(next.weekNumber, next.weekDay)
                }

                is NextUp.Queued -> {
                    WidgetState.Queued(
                        next.workout.name,
                        next.weekNumber,
                        next.weekDay,
                        workoutEquipment(library, next.workout).map(::equipmentTextBlocking),
                        next.sessionParams,
                    )
                }
            }
        } ?: WidgetState.Unreadable
    } catch (e: Exception) {
        Log.w("NextUpWidget", "Couldn't work out what's next", e)
        WidgetState.Unreadable
    }

/**
 * When the day next turns under [widgetState]: at UTC's midnight, which picks the workout of the day, or
 * [zone]'s, by which a rest slot is spent, whichever is first.
 */
fun nextDayTurn(
    now: Instant,
    zone: TimeZone,
): Instant = minOf(nextMidnight(now, TimeZone.UTC), nextMidnight(now, zone))

private fun nextMidnight(
    now: Instant,
    zone: TimeZone,
): Instant =
    now
        .toLocalDateTime(zone)
        .date
        .plus(1, DateTimeUnit.DAY)
        .atStartOfDayIn(zone)
