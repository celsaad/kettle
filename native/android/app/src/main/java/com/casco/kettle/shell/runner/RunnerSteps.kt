package com.casco.kettle.shell.runner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.casco.kettle.domain.RunnerStep
import com.casco.kettle.shell.i18n.formatClock
import com.casco.kettle.shell.i18n.strings
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.session_header_next
import com.casco.kettle.ui.res.session_loadedDistance_nextLoad
import com.casco.kettle.ui.res.session_progress_ladderNext
import com.casco.kettle.ui.res.session_progress_ladderNextAction
import com.casco.kettle.ui.res.session_progress_readyToProgress
import com.casco.kettle.ui.res.session_progress_readyToProgressAction
import com.casco.kettle.ui.res.session_rest_add30
import com.casco.kettle.ui.res.session_rest_minus15
import com.casco.kettle.ui.res.session_rest_skip
import org.jetbrains.compose.resources.stringResource

/**
 * A step's header (#409): the label line, its kind and where it sits, then the name in the 26sp title,
 * absent on a rest, whose header says what's next instead.
 */
@Composable
internal fun StepHeader(
    label: String,
    name: String?,
    spoken: String? = null,
) {
    // A circuit's label says its round; [spoken] adds the member, which nothing else on screen does.
    val described = if (spoken == null) Modifier else Modifier.semantics { contentDescription = spoken }
    Text(label, described, style = SlotLabel, color = runnerColors.textSecondary)
    if (name != null) ExerciseName(name)
}

@Composable
internal fun ExerciseName(name: String) {
    Text(name, Modifier.padding(top = Spacing.one), style = KettleType.subtitle, color = runnerColors.text)
}

@Composable
internal fun Secondary(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(text, modifier, style = KettleType.small, color = runnerColors.textSecondary)
}

/** Last time's line with the PR badge beside it. Absent on a first-ever session: nothing to say yet. */
@Composable
internal fun PreviousRow(
    text: String?,
    beatsBest: Boolean,
    adopt: (@Composable () -> Unit)? = null,
) {
    if (text == null) return
    Row(
        Modifier.padding(top = Spacing.one),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.two),
    ) {
        if (adopt != null) adopt() else Secondary(text)
        if (beatsBest) RecordBadge()
    }
}

/**
 * The ready-to-progress cue (#714, #732), beside last time's line on a reps set or a hold: the ladder's
 * next (#715) by name, swapped in on a tap, or, with none, Swap opened over the step.
 */
@Composable
internal fun ProgressCue(context: StepContext) {
    val next = context.readings.ladderNext
    if (next != null) {
        // The name is the user's, verbatim; what a tap does is the action label, since the words don't say.
        OutlinedPill(
            stringResource(Res.string.session_progress_ladderNext, next.name),
            { context.swap(next) },
            onClickLabel = stringResource(Res.string.session_progress_ladderNextAction),
        )
    } else {
        OutlinedPill(
            stringResource(Res.string.session_progress_readyToProgress),
            { context.controls.open(Overlay.SWAP_PICKER) },
            onClickLabel = stringResource(Res.string.session_progress_readyToProgressAction),
        )
    }
}

/**
 * The bottom row on a screen the clock runs: Back, Pause or Resume in the middle, and [exit], the step's
 * Skip or Done, to the side, so the wide button a hand lands on from the floor is never the one that
 * ends the step.
 */
@Composable
internal fun ClockRow(
    context: StepContext,
    exit: RowAction,
) {
    BottomRow(pauseAction(context), back = { context.prev() }, side = exit)
}

/**
 * A rest's header: its label, then what comes next in the name's place, which on the canvas replaced
 * the Next card the bottom of the rest screen used to carry. Nothing next names nothing.
 */
@Composable
private fun RestHeader(
    step: RunnerStep,
    context: StepContext,
) {
    val next = context.readings.next
    val strings = strings()
    StepHeader(strings.stepLabel(step, context.snapshot.inputs), null, strings.circuitSpoken(step))
    if (next == null) return
    Text(
        stringResource(Res.string.session_header_next, next.label),
        Modifier.padding(top = Spacing.one),
        style = KettleType.heading,
        color = runnerColors.text,
    )
    val readings = context.readings
    // A loaded distance's next load comes straight after Next up in a short room (#730), ahead of the
    // preview line that repeats it: at 200% text the header and that line filled the scroll on their own.
    if (LocalShortStep.current && readings.nextSetLoad) {
        LoadControl(context, heading = stringResource(Res.string.session_loadedDistance_nextLoad))
    }
    Secondary(strings.previewDetail(next, readings.nextCircuit, readings.nextLoadKg, context.units))
}

/**
 * A rest counts down against its total, which −15s and +30s under the clock move, where the canvas draws them.
 * Straight after a commit it shows what was logged with Undo, and then no Back: the two would be the
 * same step back. With nothing to undo (a restored session, a set that logged nothing, an edit since),
 * Back takes Undo's place so there's always a way back.
 *
 * No Pause: a step change clears pause (#304), so a live rest never starts paused. A resume after process
 * death does land one paused (#307), and then Resume is the main action, Skip moving to the side, or the
 * clock would sit frozen with only Skip to move it on.
 */
@Composable
internal fun RestScreen(context: StepContext) {
    val logged = context.logged
    val skip = stringResource(Res.string.session_rest_skip)
    StepLayout(
        top = { context.snapshot.step?.let { RestHeader(it, context) } },
        middle = {
            // The clock alone (#477): −15s and +30s move it in place, and an "of 1:30" under it said it twice.
            // Paused, it says so and dims, as every paused clock does (#521); a rest has no bar to dim.
            PausedLine(context.paused)
            Numeral(formatClock(context.remaining), REST_NUMERAL, color = clockInk(context.paused))
        },
        // Under the clock and at 1x wherever it grows (#684): these set the number rather than show it.
        under = {
            Row(Modifier.padding(top = Spacing.two), horizontalArrangement = Arrangement.spacedBy(Spacing.two)) {
                val width = Modifier.widthIn(min = REST_BUTTON_MIN_WIDTH)
                OutlineButton(
                    stringResource(Res.string.session_rest_minus15),
                    { context.addRestSeconds(-REST_CUT_SEC) },
                    width,
                    look = ButtonLook.Compact,
                )
                OutlineButton(
                    stringResource(Res.string.session_rest_add30),
                    { context.addRestSeconds(REST_BUMP_SEC) },
                    width,
                    look = ButtonLook.Compact,
                )
            }
            // Logged with the next set: in a short room RestHeader draws it at the top instead (#730). −15s and
            // +30s only move the clock, and stay under it there too.
            if (context.readings.nextSetLoad && !LocalShortStep.current) {
                Box(Modifier.padding(top = Spacing.three)) {
                    LoadControl(context, heading = stringResource(Res.string.session_loadedDistance_nextLoad))
                }
            }
        },
        controls = { if (logged != null) LoggedPanel(logged, context) },
        bottom = {
            val back = if (logged == null) ({ context.prev() }) else null
            if (context.paused) {
                BottomRow(pauseAction(context), back, side = skipAction(context))
            } else {
                BottomRow(RowAction(skip, null, context::advance), back)
            }
        },
    )
}

private val REST_NUMERAL = 100.sp
internal const val REST_BUMP_SEC = 30.0

/** −15s (#417): cut past what's left, the rest ends on the next tick, as it would have at its end. */
private const val REST_CUT_SEC = 15.0

/** The canvas's 84dp: a short label like "+30s" was a pill narrower than a finger. */
private val REST_BUTTON_MIN_WIDTH = 84.dp
