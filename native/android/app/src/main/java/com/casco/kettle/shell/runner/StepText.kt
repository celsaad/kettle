package com.casco.kettle.shell.runner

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
import com.casco.kettle.shell.i18n.Strings
import com.casco.kettle.shell.i18n.timeRange
import com.casco.kettle.shell.i18n.timeText
import com.casco.kettle.ui.i18n.pluralText
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.format_metres
import com.casco.kettle.ui.res.format_type_amrap
import com.casco.kettle.ui.res.format_type_emom
import com.casco.kettle.ui.res.format_type_hiit
import com.casco.kettle.ui.res.library_badge_cardio
import com.casco.kettle.ui.res.library_badge_forTime
import com.casco.kettle.ui.res.preview_interval
import com.casco.kettle.ui.res.preview_round
import com.casco.kettle.ui.res.session_announce_hold
import com.casco.kettle.ui.res.session_announce_holdOpen
import com.casco.kettle.ui.res.session_announce_interval
import com.casco.kettle.ui.res.session_announce_loadedDistance
import com.casco.kettle.ui.res.session_announce_reps
import com.casco.kettle.ui.res.session_announce_rest
import com.casco.kettle.ui.res.session_countingUp
import com.casco.kettle.ui.res.session_upcoming_detail
import com.casco.kettle.ui.res.session_upcoming_intervals
import com.casco.kettle.ui.res.session_upcoming_intervals_zero
import com.casco.kettle.ui.res.session_upcoming_minutes
import com.casco.kettle.ui.res.session_upcoming_minutes_zero
import com.casco.kettle.ui.res.session_upcoming_moreIntervals
import com.casco.kettle.ui.res.session_upcoming_moreIntervals_zero
import com.casco.kettle.ui.res.session_upcoming_moreMinutes
import com.casco.kettle.ui.res.session_upcoming_moreMinutes_zero
import com.casco.kettle.ui.res.session_upcoming_moreRounds
import com.casco.kettle.ui.res.session_upcoming_moreRounds_zero
import com.casco.kettle.ui.res.session_upcoming_moreSets
import com.casco.kettle.ui.res.session_upcoming_moreSets_zero
import com.casco.kettle.ui.res.session_upcoming_rounds
import com.casco.kettle.ui.res.session_upcoming_rounds_zero
import com.casco.kettle.ui.res.session_upcoming_sets
import com.casco.kettle.ui.res.session_upcoming_sets_zero
import com.casco.kettle.ui.res.session_upcoming_targetHold
import com.casco.kettle.ui.res.session_upcoming_targetHoldOpen
import com.casco.kettle.ui.res.session_upcoming_targetReps
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource

// The step's own words: its clock and targets, what a screen reader hears as it comes up, and Home's
// preview lines. Placeholders go in the alphabetical order of their names, as in RunnerText.

/** "0:15" or "0:15–0:25". */
fun holdTargetText(target: HoldTarget): String = timeRange(target.minSec, target.maxSec)

/** An interval variant's name, as the library's type filter and badges say it, never its YAML id (#462). */
internal fun Strings.variantName(variant: IntervalVariant): String =
    getString(
        when (variant) {
            IntervalVariant.HIIT -> Res.string.format_type_hiit

            IntervalVariant.EMOM -> Res.string.format_type_emom

            IntervalVariant.AMRAP -> Res.string.format_type_amrap

            // Its badge's, capitalised, for the same reason as cardio's.
            IntervalVariant.FOR_TIME -> Res.string.library_badge_forTime

            // Its badge's: format.type's lower-case "cardio" is for lists, where it reads mid-sentence.
            IntervalVariant.CARDIO -> Res.string.library_badge_cardio
        },
    )

fun repsTargetText(target: RepsTarget): String = target.max?.let { "${target.min}–$it" } ?: "${target.min}"

/**
 * What a screen reader hears as a step comes up (§3.10): one sentence per step. A hold announces its
 * end, which is when it will actually stop, and a rest its configured seconds, not the +30s-moved end.
 * A reps set says the [reps] it opened on, from last time, which is what the counter shows.
 */
fun Strings.announcement(
    step: RunnerStep,
    reps: Long? = null,
): String =
    when (step) {
        is RunnerStep.Hold -> {
            step.holdEndSec?.let {
                getString(
                    Res.string.session_announce_hold,
                    "${step.setIndex}",
                    step.exerciseName,
                    jsNumber(it),
                    "${step.setTotal}",
                )
            }
                ?: getString(
                    Res.string.session_announce_holdOpen,
                    "${step.setIndex}",
                    step.exerciseName,
                    "${step.setTotal}",
                )
        }

        is RunnerStep.LoadedDistance -> {
            getString(
                Res.string.session_announce_loadedDistance,
                getString(Res.string.format_metres, jsNumber(step.distanceMeters)),
                "${step.setIndex}",
                step.exerciseName,
                "${step.setTotal}",
            )
        }

        is RunnerStep.Reps -> {
            getString(
                Res.string.session_announce_reps,
                "${step.setIndex}",
                step.exerciseName,
                "${reps ?: step.targetReps}",
                "${step.setTotal}",
            )
        }

        is RunnerStep.Interval -> {
            getString(
                Res.string.session_announce_interval,
                "${step.setIndex}",
                step.exerciseName,
                jsNumber(step.targetSec),
                "${step.setTotal}",
            )
        }

        is RunnerStep.Rest -> {
            getString(Res.string.session_announce_rest, jsNumber(step.seconds))
        }
    }

/** A work step's target, as Home's preview words it ("target 8–12"); Coming up has its own (#479). */
fun Strings.upcomingTarget(step: WorkStep): String =
    when (step) {
        is RunnerStep.Reps -> {
            getString(Res.string.session_upcoming_targetReps, repsTargetText(repsTarget(step)))
        }

        is RunnerStep.Hold -> {
            holdTarget(step)?.let { getString(Res.string.session_upcoming_targetHold, holdTargetText(it)) }
                ?: getString(Res.string.session_upcoming_targetHoldOpen)
        }

        is RunnerStep.LoadedDistance -> {
            getString(Res.string.format_metres, jsNumber(step.distanceMeters))
        }

        is RunnerStep.Interval -> {
            intervalLine(step, rounds = false)
        }
    }

/** "2 more sets · target 8", or the target alone for one-shot work. */
fun Strings.upcomingDetail(item: UpcomingItem.Exercise): String {
    val target = upcomingTarget(item.step)
    val unit = item.unit ?: return target
    val (fresh, more) = COUNT_KEYS.getValue(unit)
    val (plural, zero) = if (item.started) more else fresh
    return getString(Res.string.session_upcoming_detail, pluralText(plural, zero, item.left), target)
}

/**
 * "HIIT · round 2 of 4", "EMOM · 0:30" or "Cardio · counting up": the variant by its name, then how far
 * in. [rounds] says the round when there are several; Coming up's targets don't.
 */
internal fun Strings.intervalLine(
    step: RunnerStep.Interval,
    rounds: Boolean,
): String {
    val progress =
        when {
            step.countUp -> getString(Res.string.session_countingUp)
            rounds && step.setTotal > 1 -> getString(Res.string.preview_round, "${step.setIndex}", "${step.setTotal}")
            else -> timeText(step.targetSec)
        }
    return getString(Res.string.preview_interval, progress, variantName(step.variant))
}

/** A plural and the `_zero` string `pluralText` reads ahead of it. */
internal typealias Counted = Pair<PluralStringResource, StringResource>

internal val COUNT_KEYS: Map<WorkUnit, Pair<Counted, Counted>> =
    mapOf(
        WorkUnit.SET to
            (
                (Res.plurals.session_upcoming_sets to Res.string.session_upcoming_sets_zero) to
                    (Res.plurals.session_upcoming_moreSets to Res.string.session_upcoming_moreSets_zero)
            ),
        WorkUnit.ROUND to
            (
                (Res.plurals.session_upcoming_rounds to Res.string.session_upcoming_rounds_zero) to
                    (Res.plurals.session_upcoming_moreRounds to Res.string.session_upcoming_moreRounds_zero)
            ),
        WorkUnit.MINUTE to
            (
                (Res.plurals.session_upcoming_minutes to Res.string.session_upcoming_minutes_zero) to
                    (Res.plurals.session_upcoming_moreMinutes to Res.string.session_upcoming_moreMinutes_zero)
            ),
        WorkUnit.INTERVAL to
            (
                (Res.plurals.session_upcoming_intervals to Res.string.session_upcoming_intervals_zero) to
                    (Res.plurals.session_upcoming_moreIntervals to Res.string.session_upcoming_moreIntervals_zero)
            ),
    )
