package com.casco.kettle.shell.runner

import com.casco.kettle.domain.SessionEntry
import com.casco.kettle.domain.TimelineStop
import com.casco.kettle.domain.WorkUnit
import com.casco.kettle.domain.jsNumber
import com.casco.kettle.shell.i18n.Strings
import com.casco.kettle.shell.i18n.formatClock
import com.casco.kettle.shell.i18n.timeText
import com.casco.kettle.ui.i18n.pluralText
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.session_amrap_rounds
import com.casco.kettle.ui.res.session_amrap_rounds_zero
import com.casco.kettle.ui.res.session_comingUp_afterLastRound
import com.casco.kettle.ui.res.session_comingUp_afterRound
import com.casco.kettle.ui.res.session_comingUp_noRestBetween
import com.casco.kettle.ui.res.session_comingUp_reps
import com.casco.kettle.ui.res.session_comingUp_reps_zero
import com.casco.kettle.ui.res.session_comingUp_restBetween
import com.casco.kettle.ui.res.session_comingUp_rests
import com.casco.kettle.ui.res.session_comingUp_thenRound
import com.casco.kettle.ui.res.session_comingUp_thenRound_zero
import com.casco.kettle.ui.res.session_comingUp_thenRounds
import com.casco.kettle.ui.res.session_comingUp_thenRounds_zero
import com.casco.kettle.ui.res.session_end_done
import com.casco.kettle.ui.res.session_upcoming_detail
import com.casco.kettle.ui.res.summary_cardioDistance

// The words on Coming up's stops (#415). Logged values come from the session file as written; counts
// from the steps, and targets from `ComingUpTargets.kt`'s own lines (#479).

/**
 * A stop done, as it was logged: "3 sets · 10, 9, 8", "2 sets · 30, 28 s", "8 rounds", "5 minutes".
 * Null without an entry (work that logged nothing), which the tick alone then says: its planned count
 * would read as work done.
 */
internal fun Strings.doneDetail(
    stop: TimelineStop.Exercise,
    entry: SessionEntry?,
): String? =
    when (entry) {
        is SessionEntry.Reps -> {
            withCount(stop, entry.sets.size, entry.sets.joinToString(", ") { "${it.reps}" })
        }

        is SessionEntry.TimedHold -> {
            withCount(stop, entry.sets.size, holdValues(entry.sets.map { it.holdSec }))
        }

        is SessionEntry.LoadedDistance -> {
            withCount(stop, entry.sets.size, holdValues(entry.sets.map { it.durationSec }))
        }

        is SessionEntry.Amrap -> {
            pluralText(
                Res.plurals.session_amrap_rounds,
                Res.string.session_amrap_rounds_zero,
                entry.roundsCompleted.toInt(),
            )
        }

        // A finish is its time; a capped run its rounds, as an AMRAP's (#650).
        is SessionEntry.ForTime -> {
            if (entry.finished) {
                formatClock(entry.elapsedSec)
            } else {
                pluralText(
                    Res.plurals.session_amrap_rounds,
                    Res.string.session_amrap_rounds_zero,
                    entry.roundsCompleted.toInt(),
                )
            }
        }

        is SessionEntry.Cardio -> {
            entry.distanceMeters?.takeIf { it > 0 }?.let { getString(Res.string.summary_cardioDistance, jsNumber(it)) }
                ?: entry.durationSec?.let(::formatClock)
                ?: getString(Res.string.session_end_done)
        }

        is SessionEntry.Hiit -> {
            stepCount(WorkUnit.ROUND, entry.roundsCompleted.toInt())
        }

        is SessionEntry.Emom -> {
            stepCount(stop.unit, entry.minutes.size)
        }

        is SessionEntry.Rest, null -> {
            null
        }
    }

/** A circuit member done this round, its round's own value: "12 reps", "30 s". */
internal fun Strings.roundValue(
    entry: SessionEntry?,
    round: Long,
): String? {
    val index = (round - 1).toInt()
    return when (entry) {
        is SessionEntry.Reps -> {
            entry.sets.getOrNull(index)?.let {
                pluralText(Res.plurals.session_comingUp_reps, Res.string.session_comingUp_reps_zero, it.reps.toInt())
            }
        }

        is SessionEntry.TimedHold -> {
            entry.sets.getOrNull(index)?.let { holdValues(listOf(it.holdSec)) }
        }

        else -> {
            null
        }
    }
}

/**
 * "No rest between moves · 1:00 after each round": the rest between moves always said, none included,
 * and the rest after each round only when there is one.
 */
internal fun Strings.loopRests(stop: TimelineStop.Loop): String {
    val moves =
        stop.betweenMovesSec?.let { getString(Res.string.session_comingUp_restBetween, formatClock(it)) }
            ?: getString(Res.string.session_comingUp_noRestBetween)
    val rounds =
        stop.afterRoundSec?.let { getString(Res.string.session_comingUp_afterRound, formatClock(it)) }
            ?: return moves
    return getString(Res.string.session_comingUp_rests, moves, rounds)
}

/** "Then round 3: all 3 again", "Then rounds 3–5: all 3 again", or null on the last. */
internal fun Strings.thenRounds(stop: TimelineStop.Loop): String? {
    val next = stop.round + 1
    val members = stop.members.size
    return when {
        next > stop.lastRound -> {
            null
        }

        next == stop.lastRound -> {
            pluralText(
                Res.plurals.session_comingUp_thenRound,
                Res.string.session_comingUp_thenRound_zero,
                members,
                "$next",
            )
        }

        else -> {
            pluralText(
                Res.plurals.session_comingUp_thenRounds,
                Res.string.session_comingUp_thenRounds_zero,
                members,
                "$next",
                "${stop.lastRound}",
            )
        }
    }
}

/** "After round 3" under End, when the circuit's last round is what ends the workout (#479). */
internal fun Strings.afterLastRound(last: TimelineStop?): String? {
    val round =
        when (last) {
            is TimelineStop.Loop -> last.lastRound
            is TimelineStop.Circuit -> last.rounds
            else -> return null
        }
    return getString(Res.string.session_comingUp_afterLastRound, "$round")
}

private fun Strings.withCount(
    stop: TimelineStop.Exercise,
    count: Int,
    values: String,
): String = getString(Res.string.session_upcoming_detail, stepCount(stop.unit, count) ?: "$count", values)

private fun Strings.stepCount(
    unit: WorkUnit?,
    count: Int,
): String? {
    val (plural, zero) = COUNT_KEYS.getValue(unit ?: return null).first
    return pluralText(plural, zero, count)
}

private fun holdValues(seconds: List<Double>): String = seconds.joinToString(", ") { timeText(it) }
