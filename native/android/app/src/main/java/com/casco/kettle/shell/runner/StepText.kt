package com.casco.kettle.shell.runner

import android.content.res.Resources
import com.casco.kettle.domain.HoldTarget
import com.casco.kettle.domain.IntervalVariant
import com.casco.kettle.domain.RepsTarget
import com.casco.kettle.domain.RunnerStep
import com.casco.kettle.domain.UpcomingItem
import com.casco.kettle.domain.WorkStep
import com.casco.kettle.domain.WorkUnit
import com.casco.kettle.domain.holdTarget
import com.casco.kettle.domain.jsNumber
import com.casco.kettle.domain.repsTarget
import com.casco.kettle.shell.R
import com.casco.kettle.shell.i18n.pluralText
import com.casco.kettle.shell.i18n.timeRange
import com.casco.kettle.shell.i18n.timeText

// The step's own words: its clock and targets, what a screen reader hears as it comes up, and Home's
// preview lines. Placeholders go in the alphabetical order of their names, as in RunnerText.

/** "0:15" or "0:15–0:25". */
fun holdTargetText(target: HoldTarget): String = timeRange(target.minSec, target.maxSec)

/** An interval variant's name, as the library's type filter and badges say it, never its YAML id (#462). */
internal fun Resources.variantName(variant: IntervalVariant): String =
    getString(
        when (variant) {
            IntervalVariant.HIIT -> R.string.format_type_hiit

            IntervalVariant.EMOM -> R.string.format_type_emom

            IntervalVariant.AMRAP -> R.string.format_type_amrap

            // Its badge's, capitalised, for the same reason as cardio's.
            IntervalVariant.FOR_TIME -> R.string.library_badge_forTime

            // Its badge's: format.type's lower-case "cardio" is for lists, where it reads mid-sentence.
            IntervalVariant.CARDIO -> R.string.library_badge_cardio
        },
    )

fun repsTargetText(target: RepsTarget): String = target.max?.let { "${target.min}–$it" } ?: "${target.min}"

/**
 * What a screen reader hears as a step comes up (§3.10): one sentence per step. A hold announces its
 * end, which is when it will actually stop, and a rest its configured seconds, not the +30s-moved end.
 * A reps set says the [reps] it opened on, from last time, which is what the counter shows.
 */
fun Resources.announcement(
    step: RunnerStep,
    reps: Long? = null,
): String =
    when (step) {
        is RunnerStep.Hold -> {
            step.holdEndSec?.let {
                getString(
                    R.string.session_announce_hold,
                    "${step.setIndex}",
                    step.exerciseName,
                    jsNumber(it),
                    "${step.setTotal}",
                )
            }
                ?: getString(
                    R.string.session_announce_holdOpen,
                    "${step.setIndex}",
                    step.exerciseName,
                    "${step.setTotal}",
                )
        }

        is RunnerStep.LoadedDistance -> {
            getString(
                R.string.session_announce_loadedDistance,
                getString(R.string.format_metres, jsNumber(step.distanceMeters)),
                "${step.setIndex}",
                step.exerciseName,
                "${step.setTotal}",
            )
        }

        is RunnerStep.Reps -> {
            getString(
                R.string.session_announce_reps,
                "${step.setIndex}",
                step.exerciseName,
                "${reps ?: step.targetReps}",
                "${step.setTotal}",
            )
        }

        is RunnerStep.Interval -> {
            getString(
                R.string.session_announce_interval,
                "${step.setIndex}",
                step.exerciseName,
                jsNumber(step.targetSec),
                "${step.setTotal}",
            )
        }

        is RunnerStep.Rest -> {
            getString(R.string.session_announce_rest, jsNumber(step.seconds))
        }
    }

/** A work step's target, as Home's preview words it ("target 8–12"); Coming up has its own (#479). */
fun Resources.upcomingTarget(step: WorkStep): String =
    when (step) {
        is RunnerStep.Reps -> {
            getString(R.string.session_upcoming_targetReps, repsTargetText(repsTarget(step)))
        }

        is RunnerStep.Hold -> {
            holdTarget(step)?.let { getString(R.string.session_upcoming_targetHold, holdTargetText(it)) }
                ?: getString(R.string.session_upcoming_targetHoldOpen)
        }

        is RunnerStep.LoadedDistance -> {
            getString(R.string.format_metres, jsNumber(step.distanceMeters))
        }

        is RunnerStep.Interval -> {
            intervalLine(step, rounds = false)
        }
    }

/** "2 more sets · target 8", or the target alone for one-shot work. */
fun Resources.upcomingDetail(item: UpcomingItem.Exercise): String {
    val target = upcomingTarget(item.step)
    val unit = item.unit ?: return target
    val (fresh, more) = COUNT_KEYS.getValue(unit)
    val (plural, zero) = if (item.started) more else fresh
    return getString(R.string.session_upcoming_detail, pluralText(plural, zero, item.left), target)
}

/**
 * "HIIT · round 2 of 4", "EMOM · 0:30" or "Cardio · counting up": the variant by its name, then how far
 * in. [rounds] says the round when there are several; Coming up's targets don't.
 */
internal fun Resources.intervalLine(
    step: RunnerStep.Interval,
    rounds: Boolean,
): String {
    val progress =
        when {
            step.countUp -> getString(R.string.session_countingUp)
            rounds && step.setTotal > 1 -> getString(R.string.preview_round, "${step.setIndex}", "${step.setTotal}")
            else -> timeText(step.targetSec)
        }
    return getString(R.string.preview_interval, progress, variantName(step.variant))
}

internal val COUNT_KEYS: Map<WorkUnit, Pair<Pair<Int, Int>, Pair<Int, Int>>> =
    mapOf(
        WorkUnit.SET to
            (
                (R.plurals.session_upcoming_sets to R.string.session_upcoming_sets_zero) to
                    (R.plurals.session_upcoming_moreSets to R.string.session_upcoming_moreSets_zero)
            ),
        WorkUnit.ROUND to
            (
                (R.plurals.session_upcoming_rounds to R.string.session_upcoming_rounds_zero) to
                    (R.plurals.session_upcoming_moreRounds to R.string.session_upcoming_moreRounds_zero)
            ),
        WorkUnit.MINUTE to
            (
                (R.plurals.session_upcoming_minutes to R.string.session_upcoming_minutes_zero) to
                    (R.plurals.session_upcoming_moreMinutes to R.string.session_upcoming_moreMinutes_zero)
            ),
        WorkUnit.INTERVAL to
            (
                (R.plurals.session_upcoming_intervals to R.string.session_upcoming_intervals_zero) to
                    (R.plurals.session_upcoming_moreIntervals to R.string.session_upcoming_moreIntervals_zero)
            ),
    )
