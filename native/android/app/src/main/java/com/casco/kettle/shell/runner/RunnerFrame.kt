package com.casco.kettle.shell.runner

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.RunnerCommand
import com.casco.kettle.domain.RunnerPlan
import com.casco.kettle.domain.RunnerStep
import com.casco.kettle.domain.workProgress
import com.casco.kettle.shell.i18n.strings
import com.casco.kettle.shell.theme.DialogAction
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.common_close
import com.casco.kettle.ui.res.session_adhoc_addExercise
import com.casco.kettle.ui.res.session_adhoc_addShort
import com.casco.kettle.ui.res.session_adhoc_body
import com.casco.kettle.ui.res.session_adhoc_title
import com.casco.kettle.ui.res.session_finish_label
import com.casco.kettle.ui.res.session_nothingToRun_body
import com.casco.kettle.ui.res.session_nothingToRun_title
import com.casco.kettle.ui.res.session_restDay_body
import com.casco.kettle.ui.res.session_restDay_title
import com.casco.kettle.ui.res.session_tooLong_body
import com.casco.kettle.ui.res.session_tooLong_startAnyway
import com.casco.kettle.ui.res.session_tooLong_title
import com.casco.kettle.ui.res.session_upcoming_hint
import org.jetbrains.compose.resources.stringResource

/**
 * A running session: the header, the circuit crumb and the step on screen, or the ad-hoc parked
 * screen. Hidden from accessibility while anything is open over it, so a screen reader stays there.
 */
@Composable
internal fun Frame(
    view: RunnerView.Running,
    context: StepContext,
    open: Set<Overlay>,
) {
    val hidden = if (open.isEmpty()) Modifier else Modifier.clearAndSetSemantics {}
    val controls = context.controls
    val step = view.snapshot.step
    if (step == null) {
        // Only an ad-hoc session parks here, at its start and after each exercise. Its Finish asks
        // nothing: there is no set on screen to lose.
        if (view.snapshot.adhoc) {
            Notice(
                hidden,
                stringResource(Res.string.session_adhoc_title),
                stringResource(Res.string.session_adhoc_body),
                DialogAction(
                    stringResource(Res.string.session_adhoc_addExercise),
                ) { controls.open(Overlay.ADD_PICKER) },
                DialogAction(stringResource(Res.string.session_finish_label)) {
                    controls.send(RunnerCommand.Finish(view.snapshot.visit))
                },
            )
        }
        return
    }
    // No top padding: the top bar is 48dp of targets around a line of text, so its words already sit
    // clear of the status bar. The progress bar runs full width under it, then the step's own header.
    Column(hidden.fillMaxSize().padding(bottom = Spacing.three)) {
        Header(view, Overlay.UPCOMING in open, controls)
        workProgress(view.snapshot.steps, view.snapshot.stepIndex).let { ProgressTrack(it.done, it.total) }
        Spacer(Modifier.height(Spacing.three))
        Box(Modifier.weight(1f)) {
            // Each step starts at the top (#521): since its header scrolls with the middle, two steps of a
            // kind in a row (circuit members, Back) shared a scroll, and the next arrived with its name off.
            key(view.snapshot.visit) {
                when (step) {
                    is RunnerStep.Hold -> HoldScreen(step, context)
                    is RunnerStep.Reps -> RepsScreen(step, context)
                    is RunnerStep.LoadedDistance -> LoadedDistanceScreen(step, context)
                    is RunnerStep.Interval -> IntervalScreen(step, context)
                    is RunnerStep.Rest -> RestScreen(context)
                }
            }
        }
    }
}

@Composable
private fun Header(
    view: RunnerView.Running,
    upcomingOpen: Boolean,
    controls: StepControls,
) {
    val snapshot = view.snapshot
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.two),
    ) {
        WorkoutName(view, upcomingOpen, Modifier.weight(1f)) { controls.open(Overlay.UPCOMING) }
        // Ad-hoc only: a planned workout knows what it holds, and here it's the only way to queue anything.
        if (snapshot.adhoc) {
            TextControl(stringResource(Res.string.session_adhoc_addShort), { controls.open(Overlay.ADD_PICKER) })
        }
        EndPill(controls.confirmFinish)
    }
}

/**
 * The workout's name, which opens Coming up: a chevron and nothing louder, being read mid-set. Named by
 * its own text, so it takes a hint rather than a label, which Voice Control would have to match.
 */
@Composable
private fun WorkoutName(
    view: RunnerView.Running,
    upcomingOpen: Boolean,
    modifier: Modifier,
    openUpcoming: () -> Unit,
) {
    val strings = strings()
    val hint = stringResource(Res.string.session_upcoming_hint)
    Row(
        modifier
            .heightIn(min = MinTarget)
            // The hint as the click's own label: a second onClick in semantics lost to the clickable's.
            .clickable(role = Role.Button, onClickLabel = hint, onClick = openUpcoming)
            .semantics {
                if (!upcomingOpen) {
                    expand {
                        openUpcoming()
                        true
                    }
                }
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.one),
    ) {
        TopBarName(strings.sessionName(view.plan.workout?.name), Modifier.weight(1f, fill = false))
        Chevron()
    }
}

/**
 * End, top right: an outlined pill. On a running session it asks first ([EndSheet]); on the count-in,
 * where nothing is written yet, it leaves at once. Named by its word, so Voice Control matches what's on
 * screen; 44dp drawn in its 48dp target, as the canvas draws it.
 */
@Composable
internal fun EndPill(onClick: () -> Unit) {
    OutlinedPill(stringResource(Res.string.session_finish_label), onClick, minWidth = END_WIDTH)
}

/**
 * The workout's name in the top bar, the running session's and the count-in's alike, so the two can't
 * drift apart: one line, ellipsized, in ink at `rowLabel` as the board draws it (#476). The step's 26sp
 * name below still leads.
 */
@Composable
internal fun TopBarName(
    name: String,
    modifier: Modifier = Modifier,
) {
    Text(
        name,
        modifier,
        style = KettleType.rowLabel,
        color = runnerColors.text,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** A down chevron, drawn: RN's is an SVG path, and a text glyph would change with the font. */
@Composable
private fun Chevron() {
    // The name's own ink, as the board draws it (#476).
    val color = runnerColors.text
    Canvas(Modifier.size(12.dp)) {
        val stroke = 1.5.dp.toPx()
        val w = size.width
        val left = Offset(w * CHEVRON_INSET, w * CHEVRON_TOP)
        val tip = Offset(w / 2, w * CHEVRON_BOTTOM)
        val right = Offset(w * (1 - CHEVRON_INSET), w * CHEVRON_TOP)
        drawLine(color, left, tip, stroke, StrokeCap.Round)
        drawLine(color, tip, right, stroke, StrokeCap.Round)
    }
}

/** The shape the pre-runner and parked screens share: a title, a line, one action and maybe a second. */
@Composable
private fun Notice(
    modifier: Modifier,
    title: String,
    body: String,
    primary: DialogAction,
    secondary: DialogAction? = null,
) {
    CenteredColumn(modifier) {
        Text(
            title,
            Modifier.semantics {
                heading()
            },
            style = KettleType.subtitle,
            color = runnerColors.text,
            textAlign = TextAlign.Center,
        )
        Text(body, style = KettleType.small, color = runnerColors.textSecondary, textAlign = TextAlign.Center)
        CompactButton(primary.label, primary.onClick, Modifier.padding(top = Spacing.two))
        if (secondary != null) TextControl(secondary.label, secondary.onClick, Modifier.padding(top = Spacing.two))
    }
}

/** What a plan that doesn't start by itself says before any count-in (§3.1). Missing draws nothing. */
@Composable
internal fun Before(
    plan: RunnerPlan,
    actions: RunnerActions,
) {
    val close = DialogAction(stringResource(Res.string.common_close), actions.leave)
    when (plan) {
        RunnerPlan.RestWeek -> {
            Notice(
                Modifier,
                stringResource(Res.string.session_restDay_title),
                stringResource(Res.string.session_restDay_body),
                close,
            )
        }

        is RunnerPlan.NoSteps -> {
            Notice(
                Modifier,
                stringResource(Res.string.session_nothingToRun_title),
                stringResource(Res.string.session_nothingToRun_body, plan.workout.name),
                close,
            )
        }

        // Said here, with a control, rather than as a banner over a count-in gone in three seconds.
        is RunnerPlan.TooLong -> {
            Notice(
                Modifier,
                stringResource(Res.string.session_tooLong_title),
                stringResource(
                    Res.string.session_tooLong_body,
                    plan.plan.workout
                        ?.name
                        .orEmpty(),
                ),
                DialogAction(stringResource(Res.string.session_tooLong_startAnyway), actions.startAnyway),
                close,
            )
        }

        RunnerPlan.Missing, is RunnerPlan.Runnable -> {}
    }
}

private const val CHEVRON_INSET = 0.25f
private const val CHEVRON_TOP = 0.375f
private const val CHEVRON_BOTTOM = 0.625f

private val END_WIDTH = 56.dp
