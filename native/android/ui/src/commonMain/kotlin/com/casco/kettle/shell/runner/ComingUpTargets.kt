package com.casco.kettle.shell.runner

import com.casco.kettle.domain.RunnerStep
import com.casco.kettle.domain.SessionEntry
import com.casco.kettle.domain.TimelineStop
import com.casco.kettle.domain.WorkStep
import com.casco.kettle.domain.holdTarget
import com.casco.kettle.domain.jsNumber
import com.casco.kettle.domain.lastRoundReps
import com.casco.kettle.domain.repsTarget
import com.casco.kettle.shell.i18n.Strings
import com.casco.kettle.ui.i18n.pluralText
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.format_metres
import com.casco.kettle.ui.res.session_comingUp_hold
import com.casco.kettle.ui.res.session_comingUp_holdOpen
import com.casco.kettle.ui.res.session_comingUp_lastRound
import com.casco.kettle.ui.res.session_comingUp_nowHoldOpen
import com.casco.kettle.ui.res.session_comingUp_nowLine
import com.casco.kettle.ui.res.session_comingUp_nowTarget
import com.casco.kettle.ui.res.session_comingUp_reps
import com.casco.kettle.ui.res.session_comingUp_repsRange
import com.casco.kettle.ui.res.session_comingUp_reps_zero
import com.casco.kettle.ui.res.session_setOf
import com.casco.kettle.ui.res.session_upcoming_detail

// Coming up's targets (#479): "Target" only on the stop on screen, the number alone on the stops ahead.
// Their own lines rather than Home's preview's, which keeps "target 8–12".

/** A stop ahead: "3 sets · 8–12 reps", the target alone for one-shot work. */
internal fun Strings.nextDetail(stop: TimelineStop.Exercise): String {
    val target = aheadTarget(stop.step)
    val unit = stop.unit ?: return target
    val (plural, zero) = COUNT_KEYS.getValue(unit).first
    return getString(Res.string.session_upcoming_detail, pluralText(plural, zero, stop.count), target)
}

/**
 * The stop on screen: "Set 2 of 4 · Target 8–12", or an interval's own line. Only the stop on screen says
 * "Target" (#479); the stops ahead give the number alone, which reads as what's planned.
 */
internal fun Strings.nowDetail(step: WorkStep): String =
    when (step) {
        is RunnerStep.Interval -> {
            intervalLine(step, rounds = true)
        }

        else -> {
            getString(
                Res.string.session_comingUp_nowLine,
                getString(Res.string.session_setOf, "${step.setIndex}", "${step.setTotal}"),
                nowTarget(step),
            )
        }
    }

/**
 * A circuit member on screen: "Target 12–20", and from round 2 "· round 1: 16", the step screen's own
 * reference and held to the same check (`lastRoundReps`), so the two never disagree.
 */
internal fun Strings.loopNowDetail(
    step: WorkStep,
    entry: SessionEntry?,
): String {
    val target = if (step is RunnerStep.Interval) intervalLine(step, rounds = false) else nowTarget(step)
    val reps = (step as? RunnerStep.Reps)?.let { lastRoundReps(it, entry) } ?: return target
    val round = (step.circuit?.round ?: 1) - 1
    return getString(
        Res.string.session_comingUp_nowLine,
        target,
        getString(Res.string.session_comingUp_lastRound, "$reps", "$round"),
    )
}

/** "Target 8–12", "Target 20–45 s", or "Max hold" for an open hold, as it reads ahead. */
private fun Strings.nowTarget(step: WorkStep): String =
    when (step) {
        is RunnerStep.Reps -> {
            getString(Res.string.session_comingUp_nowTarget, repsTargetText(repsTarget(step)))
        }

        is RunnerStep.Hold -> {
            holdTarget(step)?.let { getString(Res.string.session_comingUp_nowTarget, holdTargetText(it)) }
                ?: getString(Res.string.session_comingUp_nowHoldOpen)
        }

        is RunnerStep.LoadedDistance -> {
            getString(Res.string.format_metres, jsNumber(step.distanceMeters))
        }

        is RunnerStep.Interval -> {
            intervalLine(step, rounds = false)
        }
    }

/** A stop ahead's target, no "target" before it: "8–12 reps", "12 reps", "hold 20–45 s", "max hold". */
internal fun Strings.aheadTarget(step: WorkStep): String =
    when (step) {
        is RunnerStep.Reps -> {
            val target = repsTarget(step)
            if (target.max == null) {
                pluralText(Res.plurals.session_comingUp_reps, Res.string.session_comingUp_reps_zero, target.min.toInt())
            } else {
                getString(Res.string.session_comingUp_repsRange, repsTargetText(target))
            }
        }

        is RunnerStep.Hold -> {
            holdTarget(step)?.let { getString(Res.string.session_comingUp_hold, holdTargetText(it)) }
                ?: getString(Res.string.session_comingUp_holdOpen)
        }

        is RunnerStep.LoadedDistance -> {
            getString(Res.string.format_metres, jsNumber(step.distanceMeters))
        }

        is RunnerStep.Interval -> {
            intervalLine(step, rounds = false)
        }
    }
