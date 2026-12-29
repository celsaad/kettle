package com.casco.kettle.shell.runner

import com.casco.kettle.domain.CircuitPosition
import com.casco.kettle.domain.IntervalVariant
import com.casco.kettle.domain.RunnerSnapshot
import com.casco.kettle.domain.RunnerStep
import com.casco.kettle.domain.StepInputs
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.domain.WorkStep
import com.casco.kettle.shell.i18n.Strings
import com.casco.kettle.shell.i18n.formatClock
import com.casco.kettle.shell.i18n.timeText
import com.casco.kettle.shell.i18n.weightText
import com.casco.kettle.ui.i18n.pluralText
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.format_loadedSet
import com.casco.kettle.ui.res.preview_roundOf
import com.casco.kettle.ui.res.preview_set
import com.casco.kettle.ui.res.session_adhoc_title
import com.casco.kettle.ui.res.session_amrap_roundDone
import com.casco.kettle.ui.res.session_amrap_rounds
import com.casco.kettle.ui.res.session_amrap_rounds_zero
import com.casco.kettle.ui.res.session_done
import com.casco.kettle.ui.res.session_forTime_finished
import com.casco.kettle.ui.res.session_forTime_roundsOf
import com.casco.kettle.ui.res.session_forTime_roundsOf_zero
import com.casco.kettle.ui.res.session_header_next
import com.casco.kettle.ui.res.session_notification_chipSet
import com.casco.kettle.ui.res.session_notification_getReady
import com.casco.kettle.ui.res.session_notification_rest
import com.casco.kettle.ui.res.session_paused
import com.casco.kettle.ui.res.session_prev
import com.casco.kettle.ui.res.session_reps_logSet
import com.casco.kettle.ui.res.session_rest_add30
import com.casco.kettle.ui.res.session_rest_skip
import com.casco.kettle.ui.res.session_resume
import com.casco.kettle.ui.res.session_undo
import com.casco.kettle.ui.res.summary_amrap

/** A chronometer in the shade: counting down to [baseWallMs], or up from it. */
data class Chronometer(
    val baseWallMs: Long,
    val countDown: Boolean,
)

/**
 * What the ongoing notification says, and the session controls on it (docs/watch-remote-plan.md). The
 * step leads: [title] is the exercise's name verbatim, or "Rest" or "Get ready"; [text] is one detail line
 * or none; [subText] is the workout's name, kept off the title, where it cost a round watch face two lines.
 * [shortText] is the Android 16 status-bar chip's text where no [chronometer] stands in for it. [actions]
 * are aimed at [aim], and there are none without one.
 */
data class OngoingContent(
    val title: String,
    val text: String?,
    val subText: String?,
    val chronometer: Chronometer?,
    val shortText: String? = null,
    val actions: List<SessionAction> = emptyList(),
    val aim: SessionAim? = null,
)

/**
 * The ongoing notification for [view]: a chronometer for a timed step (down for a countdown, up for a
 * hold or count-up cardio, as the screen shows them), none for reps or while paused.
 */
fun ongoingContent(
    strings: Strings,
    view: RunnerView.Active,
): OngoingContent {
    val workout = strings.sessionName(view.plan.workout?.name)
    return when (view) {
        is RunnerView.CountingIn -> {
            val first = view.plan.steps.firstNotNullOfOrNull { (it as? WorkStep)?.exerciseName }
            val getReady = strings.getString(Res.string.session_notification_getReady)
            OngoingContent(getReady, first, workout, Chronometer(view.countIn.endsAt, true))
        }

        is RunnerView.Running -> {
            strings.runningContent(view, workout)
        }
    }
}

private fun Strings.runningContent(
    view: RunnerView.Running,
    workout: String,
): OngoingContent {
    val snapshot = view.snapshot
    val step = snapshot.step ?: return OngoingContent(getString(Res.string.session_adhoc_title), null, workout, null)
    val title = (step as? WorkStep)?.exerciseName ?: getString(Res.string.session_notification_rest)
    val aim = SessionAim(snapshot.sessionId, snapshot.visit)
    return if (snapshot.clock.paused) {
        pausedContent(title, workout, aim)
    } else {
        stepContent(step, title, workout, aim, view)
    }
}

/** Paused: no clock, the chip says so, and Resume is the only button. */
private fun Strings.pausedContent(
    title: String,
    workout: String,
    aim: SessionAim,
): OngoingContent {
    val paused = getString(Res.string.session_paused)
    val resume = SessionAction(getString(Res.string.session_resume), SessionControl.Resume)
    return OngoingContent(title, paused, workout, null, paused, listOf(resume), aim)
}

private fun Strings.stepContent(
    step: RunnerStep,
    title: String,
    workout: String,
    aim: SessionAim,
    view: RunnerView.Running,
): OngoingContent {
    val snapshot = view.snapshot
    val clock = snapshot.clock
    val started = clock.phaseStartedAt + clock.pausedMs
    val finished = snapshot.inputs.finishedAtSec?.takeIf { step.isForTime }
    val chronometer =
        when {
            step is RunnerStep.Reps || finished != null -> {
                null
            }

            // Up even when capped (#655): the time taken is the score, not what is left of the cap.
            step.isForTime -> {
                Chronometer(started, false)
            }

            step is RunnerStep.Rest || (step is RunnerStep.Interval && !step.countUp) -> {
                Chronometer(started + (clock.stepEndSec * MS_PER_SECOND).toLong(), true)
            }

            else -> {
                Chronometer(started, false)
            }
        }
    // A reps step has no clock to put in the chip, so it says the set; not in a circuit, where its "set" is
    // the circuit's round (#473), and the detail line already says so. A held finish has no ticking clock
    // either, so the chip says the time it held.
    val chip =
        finished?.let { finishedText(it) }
            ?: (step as? RunnerStep.Reps)?.takeIf { it.circuit == null }?.let {
                getString(Res.string.session_notification_chipSet, "${it.setIndex}", "${it.setTotal}")
            }
    val back = backAction(snapshot.stepIndex, view.logged != null)
    return OngoingContent(
        title,
        detail(step, snapshot, view.context.units),
        workout,
        chronometer,
        chip,
        actions(step, snapshot.inputs, back),
        aim,
    )
}

/**
 * The step's one detail line. Reps say what Log set will log, the live inputs and not a recomputed seed,
 * so a phone edit reaches the card, in the Logged panel's words ("6 × 20 kg"); an AMRAP its rounds so
 * far, which "Round N done" counts from the wrist. Positions are the rest preview's ("Set 2 of 4"),
 * short for a round face, but for an EMOM's, which keeps the screen's line for its "minute".
 */
@Suppress("CyclomaticComplexMethod") // one branch per kind of step: splitting it would hide a missing one
private fun Strings.detail(
    step: RunnerStep,
    snapshot: RunnerSnapshot,
    units: UnitSystem,
): String? {
    val inputs = snapshot.inputs
    return when (step) {
        is RunnerStep.Rest -> {
            snapshot.steps
                .drop(snapshot.stepIndex + 1)
                .firstNotNullOfOrNull { (it as? WorkStep)?.exerciseName }
                ?.let { getString(Res.string.session_header_next, it) }
        }

        is RunnerStep.Reps -> {
            val logs =
                inputs.weightKg.takeIf { it > 0 }?.let {
                    getString(Res.string.format_loadedSet, "${inputs.reps}", weightText(it, units))
                } ?: reps(inputs.reps)
            "${setPosition(step.setIndex, step.setTotal, step.circuit)} · $logs"
        }

        is RunnerStep.Hold -> {
            setPosition(step.setIndex, step.setTotal, step.circuit)
        }

        // "Set 2 of 4 · 155 kg", the load Done will log, live as on the reps card (#675).
        is RunnerStep.LoadedDistance -> {
            listOfNotNull(
                setPosition(step.setIndex, step.setTotal, step.circuit),
                inputs.weightKg.takeIf { it > 0 }?.let { weightText(it, units) },
            ).joinToString(" · ")
        }

        is RunnerStep.Interval -> {
            when (step.variant) {
                // Its own round, as the rest preview says it: a HIIT member runs all of them on each
                // circuit visit, so the circuit's round would misname it.
                IntervalVariant.HIIT -> {
                    getString(Res.string.preview_roundOf, "${step.setIndex}", "${step.setTotal}")
                }

                IntervalVariant.EMOM -> {
                    listOfNotNull(stepLabel(step, inputs), inputs.reps.takeIf { it > 0 }?.let { reps(it) })
                        .joinToString(" · ")
                }

                IntervalVariant.AMRAP -> {
                    val rounds = inputs.roundsCompleted.toInt()
                    pluralText(Res.plurals.session_amrap_rounds, Res.string.session_amrap_rounds_zero, rounds)
                }

                IntervalVariant.FOR_TIME -> {
                    forTimeDetail(step, inputs)
                }

                IntervalVariant.CARDIO -> {
                    null
                }
            }
        }
    }
}

/** "1 of 3 rounds · 12:00 cap" racing, "Finished · 9:42" once the last round has held the clock (#655). */
private fun Strings.forTimeDetail(
    step: RunnerStep.Interval,
    inputs: StepInputs,
): String {
    inputs.finishedAtSec?.let { return finishedText(it) }
    val target = (step.targetRounds ?: 1).toInt()
    val rounds =
        pluralText(
            Res.plurals.session_forTime_roundsOf,
            Res.string.session_forTime_roundsOf_zero,
            target,
            "${inputs.roundsCompleted}",
        )
    val cap = step.targetSec.takeIf { !step.countUp }?.let { getString(Res.string.summary_amrap, timeText(it)) }
    return listOfNotNull(rounds, cap).joinToString(" · ")
}

private fun Strings.finishedText(seconds: Long): String =
    getString(Res.string.session_forTime_finished, formatClock(seconds.toDouble()))

private val RunnerStep.isForTime: Boolean
    get() = this is RunnerStep.Interval && variant == IntervalVariant.FOR_TIME

/** "Set 2 of 4", or a circuit's round, which a member's set is there (#473). */
private fun Strings.setPosition(
    setIndex: Long,
    setTotal: Long,
    circuit: CircuitPosition?,
): String =
    circuit?.let { getString(Res.string.preview_roundOf, "${it.round}", "${it.rounds}") }
        ?: getString(Res.string.preview_set, "$setIndex", "$setTotal")

/**
 * Back, or Undo where it takes back a set just logged, as the rest screen labels it; none on the first
 * step with nothing logged, where the engine has nowhere to go back to and a button can't be disabled.
 */
private fun Strings.backAction(
    stepIndex: Int,
    logged: Boolean,
): SessionAction? =
    when {
        logged -> SessionAction(getString(Res.string.session_undo), SessionControl.Prev)
        stepIndex == 0 -> null
        else -> SessionAction(getString(Res.string.session_prev), SessionControl.Prev)
    }

/**
 * The buttons while running, in the runner's own words. An EMOM's minute ends on its clock and logs what
 * the card shows, so it has no advance; an AMRAP counts rounds rather than ending, which its cap does.
 * +30s is a rest's alone, as on the screen. Finish and every edit stay on the phone.
 */
private fun Strings.actions(
    step: RunnerStep,
    inputs: StepInputs,
    back: SessionAction?,
): List<SessionAction> {
    val roundsCompleted = inputs.roundsCompleted
    val done = SessionAction(getString(Res.string.session_done), SessionControl.Advance)
    return when (step) {
        is RunnerStep.Reps -> {
            listOfNotNull(SessionAction(getString(Res.string.session_reps_logSet), SessionControl.Advance), back)
        }

        is RunnerStep.Rest -> {
            listOfNotNull(
                SessionAction(getString(Res.string.session_rest_skip), SessionControl.Advance),
                back,
                SessionAction(getString(Res.string.session_rest_add30), SessionControl.AddRest),
            )
        }

        is RunnerStep.Hold, is RunnerStep.LoadedDistance -> {
            listOfNotNull(done, back)
        }

        is RunnerStep.Interval -> {
            when (step.variant) {
                IntervalVariant.EMOM -> {
                    listOfNotNull(back)
                }

                IntervalVariant.AMRAP -> {
                    val next = roundsCompleted + 1
                    val label = getString(Res.string.session_amrap_roundDone, "$next")
                    listOfNotNull(SessionAction(label, SessionControl.Rounds(next)), back)
                }

                // Held, Done logs the finish and Undo is the round before the last, which the engine
                // reads from a held finish as taking it back (#655). Racing, it's an AMRAP's pair.
                IntervalVariant.FOR_TIME -> {
                    val target = step.targetRounds ?: 1
                    if (inputs.finishedAtSec != null) {
                        listOf(
                            done,
                            SessionAction(getString(Res.string.session_undo), SessionControl.Rounds(target - 1)),
                        )
                    } else {
                        val next = roundsCompleted + 1
                        val label = getString(Res.string.session_amrap_roundDone, "$next")
                        listOfNotNull(SessionAction(label, SessionControl.Rounds(next)), back)
                    }
                }

                IntervalVariant.HIIT, IntervalVariant.CARDIO -> {
                    listOfNotNull(done, back)
                }
            }
        }
    }
}
