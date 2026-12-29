package com.casco.kettle.shell.runner

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.casco.kettle.domain.IntervalVariant
import com.casco.kettle.domain.RunnerStep
import com.casco.kettle.domain.WorkStep
import com.casco.kettle.domain.isMinute
import com.casco.kettle.domain.jsNumber
import com.casco.kettle.shell.i18n.Strings
import com.casco.kettle.shell.i18n.formatClock
import com.casco.kettle.shell.i18n.strings
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.ui.i18n.pluralText
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.common_decrease
import com.casco.kettle.ui.res.common_increase
import com.casco.kettle.ui.res.icon_add
import com.casco.kettle.ui.res.icon_remove
import com.casco.kettle.ui.res.icon_stop
import com.casco.kettle.ui.res.session_amrap_roundDone
import com.casco.kettle.ui.res.session_amrap_rounds
import com.casco.kettle.ui.res.session_amrap_rounds_zero
import com.casco.kettle.ui.res.session_countingUp
import com.casco.kettle.ui.res.session_done
import com.casco.kettle.ui.res.session_emom_endsIn
import com.casco.kettle.ui.res.session_emom_intervalStartsIn
import com.casco.kettle.ui.res.session_emom_minuteStartsIn
import com.casco.kettle.ui.res.session_emom_resting
import com.casco.kettle.ui.res.session_interval_endsByItself
import com.casco.kettle.ui.res.session_interval_leftInInterval
import com.casco.kettle.ui.res.session_interval_leftInMinute
import com.casco.kettle.ui.res.session_interval_of
import com.casco.kettle.ui.res.session_interval_repsIntoRound
import com.casco.kettle.ui.res.session_interval_repsThisMinute
import com.casco.kettle.ui.res.session_interval_targetDistance
import com.casco.kettle.ui.res.session_interval_thenNext
import com.casco.kettle.ui.res.session_interval_thenRest
import com.casco.kettle.ui.res.session_interval_thenRound
import com.casco.kettle.ui.res.session_logged_round
import com.casco.kettle.ui.res.session_stepperAccessibility
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToLong

/**
 * HIIT, EMOM, AMRAP and cardio. A countdown's way out is a quiet "Skip", since its clock ends it; a
 * count-up's is Done, being the only way out. An AMRAP has a screen of its own ([AmrapScreen]), and so
 * does a for time ([ForTimeScreen]).
 *
 * An EMOM minute's is Done (#417): the reps are in, so the screen turns to rest for what's left of the
 * minute, and then Skip, which logs it. Done only says so on screen ([StepContext.resting]): the minute
 * still ends on its own clock and logs the stepper as it stands, which stays editable meanwhile.
 */
@Composable
internal fun IntervalScreen(
    step: RunnerStep.Interval,
    context: StepContext,
) = when (step.variant) {
    IntervalVariant.AMRAP -> AmrapScreen(step, context)
    IntervalVariant.FOR_TIME -> ForTimeScreen(step, context)
    else -> ClockScreen(step, context)
}

/** HIIT, EMOM and cardio: the clock is the screen. */
@Composable
private fun ClockScreen(
    step: RunnerStep.Interval,
    context: StepContext,
) {
    val strings = strings()
    val emom = step.variant == IntervalVariant.EMOM
    val resting = emom && context.resting
    StepLayout(
        top = {
            val label = strings.stepLabel(step, context.snapshot.inputs)
            StepHeader(
                if (resting) stringResource(Res.string.session_emom_resting, label) else label,
                step.exerciseName,
                strings.circuitSpoken(step),
            )
            // Logged, so in a short room it comes straight after the name (#730), ahead of the note: at 200% text
            // the label, the name and a two-line note filled the scroll, and the stepper was a scroll away.
            RepsThisMinute(emom, context, inTop = true)
            // Off while the minute rests out (#477): the countdown to the next one is what matters then.
            if (!resting) StepNotes(step.notes)
        },
        middle = {
            PausedLine(context.paused)
            if (resting) Secondary(strings.nextStartsIn(step))
            Numeral(
                formatClock(if (step.countUp) context.elapsed.toDouble() else context.remaining),
                CLOCK_NUMERAL,
                color = clockInk(context.paused),
            )
            if (!step.countUp) FillBar(context.spent, fill = barFill(context.paused))
            if (!resting) {
                val snapshot = context.snapshot
                ClockHint(
                    strings.caption(step),
                    strings.thenHint(
                        step,
                        snapshot.steps.getOrNull(snapshot.stepIndex + 1),
                    ),
                )
            }
        },
        under = { RepsThisMinute(emom, context, inTop = false) },
        bottom = {
            val exit =
                when {
                    step.countUp -> doneAction(context)
                    emom && !resting -> minuteDoneAction(context)
                    else -> skipAction(context)
                }
            ClockRow(context, exit)
        },
    )
}

/**
 * An EMOM minute's reps, the count the minute logs: drawn in the top when [inTop] and the room is short, and
 * under the clock when not (#730). Nothing for a HIIT or cardio step.
 */
@Composable
private fun RepsThisMinute(
    emom: Boolean,
    context: StepContext,
    inTop: Boolean,
) {
    if (!emom || LocalShortStep.current != inTop) return
    Stepper(
        stringResource(Res.string.session_interval_repsThisMinute),
        context.snapshot.inputs.reps,
        context,
        onSet = context::setReps,
    )
}

/** An EMOM minute's Done: rest out the minute on screen. Logging is still the minute's clock, or Skip. */
@Composable
private fun minuteDoneAction(context: StepContext) =
    RowAction(stringResource(Res.string.session_done), Res.drawable.icon_stop, context.controls.minute.restOut)

/** What the rest after an EMOM's Done counts down to: the next minute, or the step's end after the last. */
private fun Strings.nextStartsIn(step: RunnerStep.Interval): String {
    val next = "${step.setIndex + 1}"
    return when {
        step.setIndex >= step.setTotal -> getString(Res.string.session_emom_endsIn)
        step.isMinute -> getString(Res.string.session_emom_minuteStartsIn, next)
        else -> getString(Res.string.session_emom_intervalStartsIn, next)
    }
}

/**
 * The start of the line under the bar (#471): how the clock ends. An EMOM's counts down what's left of
 * the minute, its target being the stepper's seed; cardio's ends by itself, with its distance; HIIT's is
 * its length, with what follows at the other end ([thenHint]).
 */
private fun Strings.caption(step: RunnerStep.Interval): String {
    val distance =
        step.cardioDistanceMeters
            ?.takeIf { step.variant == IntervalVariant.CARDIO && it > 0 }
            ?.let { getString(Res.string.session_interval_targetDistance, jsNumber(it)) }
    val clock =
        when {
            step.countUp -> {
                getString(Res.string.session_countingUp)
            }

            step.variant == IntervalVariant.EMOM && step.isMinute -> {
                getString(Res.string.session_interval_leftInMinute)
            }

            step.variant == IntervalVariant.EMOM -> {
                getString(Res.string.session_interval_leftInInterval)
            }

            step.variant == IntervalVariant.CARDIO -> {
                getString(Res.string.session_interval_of, formatClock(step.targetSec)) + SEPARATOR +
                    getString(Res.string.session_interval_endsByItself)
            }

            else -> {
                getString(Res.string.session_interval_of, formatClock(step.targetSec))
            }
        }
    return listOfNotNull(distance, clock).joinToString(SEPARATOR)
}

/**
 * What a HIIT round's clock leads to, the line's far end (#471): the rest after it, the next round where
 * no rest comes between, the exercise that follows, and nothing at the session's end. A repeat round
 * isn't named as an exercise: "Then Burpees" during Burpees, with `rest_sec: 0`, read as a change of
 * exercise. A zero-second Rest block, kept as an entry, says nothing either. Only HIIT's: an EMOM's
 * minute and cardio say how they end instead.
 */
private fun Strings.thenHint(
    step: RunnerStep.Interval,
    next: RunnerStep?,
): String? {
    if (step.variant != IntervalVariant.HIIT) return null
    return when (next) {
        is RunnerStep.Rest -> {
            next.seconds.takeIf { it > 0 }?.let { getString(Res.string.session_interval_thenRest, formatClock(it)) }
        }

        is WorkStep -> {
            when {
                next.memberKey != step.memberKey -> getString(Res.string.session_interval_thenNext, next.exerciseName)

                next.setIndex > step.setIndex -> getString(Res.string.session_interval_thenRound, "${next.setIndex}")

                // A one-member circuit's next visit: the same exercise again, from its first round.
                else -> null
            }
        }

        null -> {
            null
        }
    }
}

private const val SEPARATOR = " · "
internal val ROUND_DIGITS = '0'..'9'

/**
 * An AMRAP (#417): "Round N done" is the main action, each tap a round, with Undo taking back the last;
 * Pause sits to the side, Resume taking its slot while paused, and there is no Skip, the cap or End
 * being the ways out. The extra reps come only in the last minute, since the cap ends the step and logs
 * it in one move: there is no after.
 */
@Composable
private fun AmrapScreen(
    step: RunnerStep.Interval,
    context: StepContext,
) {
    val strings = strings()
    val inputs = context.snapshot.inputs
    val rounds = inputs.roundsCompleted
    val round = rounds + 1
    StepLayout(
        top = {
            StepHeader(strings.stepLabel(step, inputs), step.exerciseName, strings.circuitSpoken(step))
            StepNotes(step.notes)
        },
        middle = {
            PausedLine(context.paused)
            Numeral(formatClock(context.remaining), CLOCK_NUMERAL, color = clockInk(context.paused))
            FillBar(context.spent, fill = barFill(context.paused))
            val count =
                pluralText(Res.plurals.session_amrap_rounds, Res.string.session_amrap_rounds_zero, rounds.toInt())
            PaceLine(count, lastTimeText(context))
        },
        under = {
            IntervalLoad(context)
            if (context.remaining <= LAST_MINUTE_SEC) {
                Stepper(
                    stringResource(Res.string.session_interval_repsIntoRound, "$round"),
                    inputs.extraReps,
                    context,
                    onSet = context::setExtraReps,
                )
            }
        },
        controls = {
            if (rounds > 0) {
                LoggedPanel(stringResource(Res.string.session_logged_round, "$rounds")) {
                    context.setRounds(rounds - 1)
                }
            }
        },
        bottom = {
            // Sized for two digits as well (#566): "Round 10 done" outgrew "Round 9 done", and near the
            // row's fit the tap that reached it restacked the row under the finger. Each digit doubled
            // covers every two-digit round; a hundred rounds is past any AMRAP worth sizing for.
            val twoDigits = ROUND_DIGITS.map { stringResource(Res.string.session_amrap_roundDone, "$it$it") }
            val label = stringResource(Res.string.session_amrap_roundDone, "$round")
            val roundDone = RowAction(label, null, { context.setRounds(round) }, listOf(label) + twoDigits)
            // Paused, Resume stays in Pause's slot and the round in the main one, unlike every other paused
            // screen (#421): there Pause is already the main action, but here Resume leading (#478) put the
            // round under the finger that had just paused, and a quick second tap logged it (#521).
            BottomRow(roundDone, back = { context.prev() }, side = pauseAction(context))
        },
    )
}

/**
 * "7 rounds · last time 7 · 16 kg": the [count] in the text's own ink, [last] time only once there is
 * one. A for time's [count] is against its target, "2 of 3 rounds".
 */
@Composable
internal fun PaceLine(
    count: String,
    last: String?,
) {
    val ink = runnerColors.text
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = ink, fontWeight = FontWeight.SemiBold)) { append(count) }
            if (last != null) append(" · $last")
        },
        style = KettleType.small,
        color = runnerColors.textSecondary,
        textAlign = TextAlign.Center,
    )
}

/**
 * A whole-number stepper whose numeral opens the pad, the Load stepper's look as the board draws both
 * (#477): outlined 56dp rounded squares at the column's edges, [name] in sentence case over a 28sp value.
 * [name] is the pad's title and what each button says it changes.
 */
@Composable
internal fun Stepper(
    name: String,
    value: Long,
    context: StepContext,
    onSet: (Long) -> Unit,
) {
    val set = { next: Long -> onSet(maxOf(0, next)) }
    val description = stringResource(Res.string.session_stepperAccessibility, name, "$value")
    // In a short room the name spans the full width above the row (#741): squeezed between − and + it wrapped
    // to two lines at 200% text, and pushed the number under the fade above the bottom row. It's hidden from
    // TalkBack there, since the value's own description says it ("Reps this minute: 8").
    val short = LocalShortStep.current
    Column(Modifier.fillMaxWidth().padding(top = if (short) 0.dp else Spacing.three)) {
        if (short) {
            Text(
                name,
                Modifier.fillMaxWidth().clearAndSetSemantics {},
                style = KettleType.small,
                color = runnerColors.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.two),
        ) {
            SymbolButton(Res.drawable.icon_remove, stringResource(Res.string.common_decrease, name), {
                set(value - 1)
            }, look = SymbolLook.Load)
            Column(
                Modifier
                    .weight(1f)
                    .heightIn(min = MinTarget)
                    .clickable(role = Role.Button) {
                        context.controls.openPad(
                            PadRequest(name, value.toDouble(), false, null) { set(it.roundToLong()) },
                        )
                    }.semantics(mergeDescendants = true) { contentDescription = description },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Centred like the value under it, should the name wrap at large text.
                if (!short) {
                    Text(
                        name,
                        style = KettleType.small,
                        color = runnerColors.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
                // A Numeral, so its size stops at 1.3× the text size: at 200% the full-size value made the middle
                // scroll on a short screen, the clock out of sight.
                Numeral("$value", STEPPER_VALUE, color = runnerColors.text)
            }
            SymbolButton(Res.drawable.icon_add, stringResource(Res.string.common_increase, name), {
                set(value + 1)
            }, look = SymbolLook.Load)
        }
    }
}

internal val CLOCK_NUMERAL = 88.sp

/** When an AMRAP offers its extra reps: the cap's last minute. A span of time, not the length [isMinute] checks. */
internal const val LAST_MINUTE_SEC = 60.0

/** The board's 28px stepper value. */
private val STEPPER_VALUE = 28.sp
