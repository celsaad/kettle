package com.casco.kettle.shell.preview

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.casco.kettle.domain.Exercise
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.RunnerPlan
import com.casco.kettle.domain.RunnerStart
import com.casco.kettle.domain.RunnerStep
import com.casco.kettle.domain.SessionParams
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.domain.Workout
import com.casco.kettle.domain.planSummary
import com.casco.kettle.domain.resolveRunnerPlan
import com.casco.kettle.domain.restsBetweenSets
import com.casco.kettle.domain.sessionOutline
import com.casco.kettle.domain.workoutEquipment
import com.casco.kettle.shell.describe.EquipmentList
import com.casco.kettle.shell.describe.contentsText
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.files.LocalLatestFiles
import com.casco.kettle.shell.form.EditIconButton
import com.casco.kettle.shell.home.weekLabel
import com.casco.kettle.shell.i18n.deviceUnitSystem
import com.casco.kettle.shell.list.ListHeaderRule
import com.casco.kettle.shell.nav.Destination
import com.casco.kettle.shell.nav.LocalNavigator
import com.casco.kettle.shell.nav.Route
import com.casco.kettle.shell.nav.runnerStartFrom
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.MaxContentWidth
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.shell.timeline.OutlineItem
import com.casco.kettle.shell.timeline.OutlineMode
import com.casco.kettle.shell.timeline.TimelineColors
import com.casco.kettle.shell.timeline.TimelineItem
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.session_nothingToRun_body
import com.casco.kettle.ui.res.session_restDay_body
import com.casco.kettle.ui.res.session_tooLong_body
import com.casco.kettle.ui.res.session_upcoming_end
import com.casco.kettle.ui.res.today_nextUp
import com.casco.kettle.ui.res.workoutPreview_edit
import com.casco.kettle.ui.res.workoutPreview_equipment
import com.casco.kettle.ui.res.workoutPreview_notFound
import org.jetbrains.compose.resources.stringResource

/** What the route table draws at `Destination.WorkoutPreview`, opened from Home's card and Program detail. */
@Composable
fun WorkoutPreviewRoute(params: Map<String, String>) {
    val navigator = LocalNavigator.current
    WorkoutPreviewScreen(runnerStartFrom(params), LocalLatestFiles.current) {
        navigator.push(Route(Destination.WorkoutEditor, mapOf("id" to it)))
    }
}

/**
 * What a workout will run, read-only (#280, #439): the exercises in order, with their sets, targets,
 * weights and rests, so you know what to get out before you press Start. For a program day, also the
 * day's note and what the program changes in it. No Start of its own: Today's and Program detail's
 * stay the ways in. [onEdit] opens the workout's editor by id.
 *
 * Its params are the session route's, and it resolves them through [resolveRunnerPlan], the runner's
 * own resolver, so a program week's overrides reach the preview exactly as they reach the session. A
 * start that names nothing is a missing workout here, never the runner's first-workout fallback: a
 * preview of a workout no one picked would be a wrong answer, not a degraded one.
 */
@Composable
fun WorkoutPreviewScreen(
    start: RunnerStart?,
    files: LatestFiles,
    onEdit: (String) -> Unit,
) {
    val library = files.library
    val units = files.preferences?.unitSystem ?: deviceUnitSystem(LocalConfiguration.current.locales[0])
    val plan =
        remember(start, library) {
            library?.let { if (start is RunnerStart.Planned) resolveRunnerPlan(start, it) else RunnerPlan.Missing }
        }
    val slot =
        remember(start, library) {
            val params = (start as? RunnerStart.Planned)?.params as? SessionParams.ProgramSlot
            library?.let { lib -> params?.let { daySlot(it, lib) } }
        }
    val header = HeaderActions(slot, onEdit)
    Box(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .widthIn(max = MaxContentWidth)
                .fillMaxWidth()
                .padding(horizontal = Spacing.three)
                .padding(bottom = Spacing.four)
                .navigationBarsPadding(),
        ) {
            // Nothing before the library is read, so a workout that is there is never called gone.
            when (plan) {
                null -> {}

                RunnerPlan.Missing -> {
                    Message(stringResource(Res.string.workoutPreview_notFound))
                }

                RunnerPlan.RestWeek -> {
                    Message(stringResource(Res.string.session_restDay_body))
                }

                is RunnerPlan.NoSteps -> {
                    Header(plan.workout, emptyList(), library, header)
                    header.slot?.let { DayNotes(it, plan.workout.id) }
                    Message(stringResource(Res.string.session_nothingToRun_body, plan.workout.name))
                }

                // A truncated workout previews the steps that will run, which is what TooLong carries.
                is RunnerPlan.TooLong -> {
                    Preview(plan.plan, library, header, units) {
                        Message(
                            stringResource(
                                Res.string.session_tooLong_body,
                                plan.plan.workout
                                    ?.name
                                    .orEmpty(),
                            ),
                        )
                    }
                }

                is RunnerPlan.Runnable -> {
                    Preview(plan, library, header, units)
                }
            }
        }
    }
}

@Composable
private fun Preview(
    plan: RunnerPlan.Runnable,
    library: Library?,
    header: HeaderActions,
    units: UnitSystem,
    note: (@Composable () -> Unit)? = null,
) {
    // Only an ad-hoc plan has no workout, and no route here names one; said rather than left blank.
    val workout = plan.workout
    if (workout == null) {
        Message(stringResource(Res.string.workoutPreview_notFound))
        return
    }
    Header(workout, plan.exercises, library, header)
    header.slot?.let { DayNotes(it, workout.id) }
    // A workout the step ceiling cuts short says so, as the runner does before its count-in: the list
    // under it is what will run, which isn't the whole workout.
    if (note != null) Box(Modifier.padding(top = Spacing.two)) { note() }
    ListHeaderRule()
    Outline(plan.steps, units)
}

/** The program day a preview is for, if any, and the pencil's action. */
private class HeaderActions(
    val slot: DaySlot?,
    val onEdit: (String) -> Unit,
)

@Composable
private fun Header(
    workout: Workout,
    exercises: List<Exercise>,
    library: Library?,
    actions: HeaderActions,
) {
    val colors = KettleTheme.colors
    val slot = actions.slot
    // A program day says whose day it is, "Dumbbell Strength · Week 3 · Day 1", not "Next up": Program
    // detail opens any day here, earlier ones too. The program's name is user data, verbatim.
    val context = slot?.let { listOfNotNull(it.program?.name, weekLabel(it.week, it.day)).joinToString(" · ") }
    Text(
        context ?: stringResource(Res.string.today_nextUp),
        style = KettleType.smallMedium,
        color = colors.textSecondary,
    )
    Row(Modifier.padding(top = Spacing.one), verticalAlignment = Alignment.CenterVertically) {
        // User data, verbatim. No line cap: this is the one screen whose job is to show all of it.
        Text(
            workout.name,
            Modifier.weight(1f).semantics { heading() },
            style = KettleType.subtitle,
            color = colors.text,
        )
        EditIconButton(stringResource(Res.string.workoutPreview_edit)) { actions.onEdit(workout.id) }
    }
    // What it holds, as Today's card counts it (#439): "3 exercises, 12 sets".
    val summary = remember(workout, exercises) { planSummary(workout, exercises) }
    contentsText(summary)?.let {
        Text(it, Modifier.padding(top = Spacing.two), style = KettleType.default, color = colors.textSecondary)
    }
    // What to get out before Start (#394), in the order the workout first reaches it; no line at all
    // when nothing is tagged.
    val equipment = remember(workout, library) { library?.let { workoutEquipment(it, workout) }.orEmpty() }
    EquipmentList(stringResource(Res.string.workoutPreview_equipment), equipment, Modifier.padding(top = Spacing.three))
}

/** The whole session on the runner's timeline, in Home's colours, ending where the runner's does. */
@Composable
private fun Outline(
    steps: List<RunnerStep>,
    units: UnitSystem,
) {
    val colors = KettleTheme.colors
    val timeline =
        TimelineColors(
            text = colors.text,
            textSecondary = colors.textSecondary,
            rail = colors.border,
            circuit = colors.accentCalm,
            kicker = colors.accentCalmText,
        )
    val items = remember(steps) { sessionOutline(steps) }
    val mode = remember(steps, units) { OutlineMode.Preview(units, restsBetweenSets(steps)) }
    Column(Modifier.padding(top = Spacing.three)) {
        items.forEach { item -> OutlineItem(item, timeline, last = false, mode) }
        TimelineItem(timeline, colors.textSecondary, last = true) {
            Text(stringResource(Res.string.session_upcoming_end), style = KettleType.code, color = colors.textSecondary)
        }
    }
}

@Composable
private fun Message(text: String) {
    Text(text, style = KettleType.small, color = KettleTheme.colors.textSecondary)
}
