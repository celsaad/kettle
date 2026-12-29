package com.casco.kettle.shell.runner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.PreviousSet
import com.casco.kettle.domain.RunnerState
import com.casco.kettle.domain.RunnerStep
import com.casco.kettle.domain.SessionEntry
import com.casco.kettle.domain.WorkStep
import com.casco.kettle.domain.canDropSet
import com.casco.kettle.domain.holdTarget
import com.casco.kettle.domain.jsNumber
import com.casco.kettle.domain.repsTarget
import com.casco.kettle.shell.i18n.Strings
import com.casco.kettle.shell.i18n.strings
import com.casco.kettle.shell.i18n.timeText
import com.casco.kettle.shell.i18n.weightText
import com.casco.kettle.shell.list.ListHeaderRule
import com.casco.kettle.shell.list.ListRow
import com.casco.kettle.shell.list.ListRowSeparator
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.shell.theme.TypeIcon
import com.casco.kettle.ui.i18n.pluralText
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.format_metres
import com.casco.kettle.ui.res.icon_expand
import com.casco.kettle.ui.res.session_done
import com.casco.kettle.ui.res.session_header_sets
import com.casco.kettle.ui.res.session_setsSheet_add
import com.casco.kettle.ui.res.session_setsSheet_added
import com.casco.kettle.ui.res.session_setsSheet_count
import com.casco.kettle.ui.res.session_setsSheet_count_zero
import com.casco.kettle.ui.res.session_setsSheet_footer
import com.casco.kettle.ui.res.session_setsSheet_footer_zero
import com.casco.kettle.ui.res.session_setsSheet_loadedSet
import com.casco.kettle.ui.res.session_setsSheet_logged
import com.casco.kettle.ui.res.session_setsSheet_now
import com.casco.kettle.ui.res.session_setsSheet_planned
import com.casco.kettle.ui.res.session_setsSheet_remove
import com.casco.kettle.ui.res.session_setsSheet_summary
import com.casco.kettle.ui.res.session_setsSheet_summary_zero
import org.jetbrains.compose.resources.stringResource

// The Sets sheet (#410): this exercise's sets this session, logged, now and planned, where a set is
// added or the last planned one removed. The same AddSet and DropSet as the −/+ it replaces, and their
// rules (no circuit, never below what's logged and on screen), so nothing new reaches the engine.

/** One set in the sheet, numbered within its member. */
internal sealed interface SetRow {
    val number: Int

    data class Logged(
        override val number: Int,
        val set: PreviousSet,
    ) : SetRow

    data class Now(
        override val number: Int,
    ) : SetRow

    /** Still to do; [added] when it's past the count the session was planned with. */
    data class Planned(
        override val number: Int,
        val added: Boolean,
    ) : SetRow
}

internal data class SetsSheetModel(
    val rows: List<SetRow>,
    /**
     * The count the session was planned with, null when the plan holds no such member (an ad-hoc
     * session's, one added mid-session, a swap's substitute): no workout to say "still says" of, and
     * nothing "added" to it.
     */
    val planned: Long?,
    /** Remove on the last row: the engine's DropSet rule, never below the sets logged and on screen. */
    val canRemoveLast: Boolean,
)

/**
 * The exercise on screen as the sheet lists it, numbered as the header numbers it: its logged sets
 * from the session file, the one on screen, then the ones still planned. After a swap that's the
 * substitute's own sets, which the swap numbers from 1, so the replaced exercise's sets aren't listed
 * under the substitute's name. Null off a reps or hold step.
 */
internal fun setsSheet(view: RunnerView.Running): SetsSheetModel? {
    val snapshot = view.snapshot
    val step = snapshot.step
    if (step !is RunnerStep.Reps && step !is RunnerStep.Hold) return null
    val logged = loggedSets(view, step.memberKey)
    val ahead = snapshot.steps.drop(snapshot.stepIndex).count { it is WorkStep && it.memberKey == step.memberKey }
    val planned = plannedSets(view, step)
    val rows =
        logged.mapIndexed { i, set -> SetRow.Logged(i + 1, set) } +
            (1..ahead).map { k ->
                val number = logged.size + k
                if (k == 1) SetRow.Now(number) else SetRow.Planned(number, added = planned != null && number > planned)
            }
    return SetsSheetModel(rows, planned, canRemoveLast = canDropSet(RunnerState(snapshot, view.session)))
}

/**
 * [step]'s member's set count as the plan built it, before any Sets edit (which rewrite the live step's
 * `setTotal`). Null when the plan holds no such member: an ad-hoc session's, one added mid-session, or
 * a swap's substitute (keyed `<key>~swap<n>`), none of which a workout planned.
 */
internal fun plannedSets(
    view: RunnerView.Running,
    step: WorkStep,
): Long? =
    view.plan.steps
        .filterIsInstance<WorkStep>()
        .firstOrNull { it.memberKey == step.memberKey }
        ?.setTotal

private fun loggedSets(
    view: RunnerView.Running,
    memberKey: String,
): List<PreviousSet> =
    when (val entry = view.snapshot.entryIndex[memberKey]?.let(view.session.entries::getOrNull)) {
        is SessionEntry.Reps -> entry.sets.map { PreviousSet.Reps(it.reps, it.weightKg) }
        is SessionEntry.TimedHold -> entry.sets.map { PreviousSet.Hold(it.holdSec) }
        else -> emptyList()
    }

/** "Sets ⌄" in the header's action row: opens the sheet. Named by its word. */
@Composable
internal fun SetsButton(open: () -> Unit) {
    Row(
        Modifier
            .sizeIn(minWidth = MinTarget, minHeight = MinTarget)
            .clickable(role = Role.Button, onClick = open)
            .padding(end = Spacing.two),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.one),
    ) {
        Text(stringResource(Res.string.session_header_sets), style = SlotLabel, color = runnerColors.textSecondary)
        TypeIcon(Res.drawable.icon_expand, KettleType.small, runnerColors.textSecondary)
    }
}

/** The sheet itself, as the canvas draws it: the name and counts with Done, the rows, Add, the footer. */
@Composable
internal fun SetsSheet(
    step: WorkStep,
    model: SetsSheetModel,
    context: StepContext,
    onClose: () -> Unit,
) {
    val total = model.rows.size
    val planned = model.planned
    OverlaySheet(null, onClose, step.exerciseName, scrolls = true) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Spacing.two)) {
            Column(Modifier.weight(1f)) {
                Text(
                    step.exerciseName,
                    Modifier.semantics { heading() },
                    style = KettleType.heading,
                    color = runnerColors.text,
                )
                Secondary(
                    if (planned != null) {
                        pluralText(
                            Res.plurals.session_setsSheet_summary,
                            Res.string.session_setsSheet_summary_zero,
                            total,
                            "$planned",
                        )
                    } else {
                        pluralText(Res.plurals.session_setsSheet_count, Res.string.session_setsSheet_count_zero, total)
                    },
                )
            }
            FilledPill(stringResource(Res.string.session_done), onClose)
        }
        Column {
            model.rows.forEachIndexed { index, row ->
                // The list's own rule above the first set, as the board draws it (#479), then hairlines.
                if (index == 0) ListHeaderRule() else ListRowSeparator()
                SetRowView(step, row, context, removable = model.canRemoveLast && index == model.rows.lastIndex)
            }
        }
        OutlineButton(
            stringResource(Res.string.session_setsSheet_add),
            { context.addSet() },
            Modifier.fillMaxWidth().padding(top = Spacing.one),
            look = ButtonLook.Compact,
        )
        if (planned != null) {
            Secondary(
                pluralText(
                    Res.plurals.session_setsSheet_footer,
                    Res.string.session_setsSheet_footer_zero,
                    planned.toInt(),
                ),
                Modifier.padding(top = Spacing.two),
            )
        }
    }
}

/** A list row, as every list in the app is: the dot, what the set is and where it stands, and Remove. */
@Composable
private fun SetRowView(
    step: WorkStep,
    row: SetRow,
    context: StepContext,
    removable: Boolean,
) {
    val strings = strings()
    val (main, status) =
        when (row) {
            is SetRow.Logged -> {
                strings.loggedText(row.set, context) to Res.string.session_setsSheet_logged
            }

            is SetRow.Now -> {
                strings.plannedText(step, context) to Res.string.session_setsSheet_now
            }

            is SetRow.Planned -> {
                strings.plannedText(step, context) to
                    if (row.added) Res.string.session_setsSheet_added else Res.string.session_setsSheet_planned
            }
        }
    ListRow {
        Row(
            Modifier.weight(1f).semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.three),
        ) {
            SetDot(row)
            Column {
                Text(main, style = KettleType.default, color = runnerColors.text)
                Text(stringResource(status), style = KettleType.small, color = runnerColors.textSecondary)
            }
        }
        if (removable) {
            OutlinedPill(
                stringResource(Res.string.session_setsSheet_remove),
                { context.dropSet() },
            )
        }
    }
}

/**
 * The set's number in a dot: filled once logged, ringed while on screen, outlined while planned. The
 * circle grows with the number: at a fixed 28dp a 2× number filled it and sat off centre. Its line is
 * centred and trimmed to the glyphs, so the number sits in the middle at any size.
 */
@Composable
private fun SetDot(row: SetRow) {
    val fill: Color?
    val ink: Color
    val edge: Color?
    when (row) {
        is SetRow.Logged -> {
            fill = runnerColors.text
            ink = runnerColors.background
            edge = null
        }

        is SetRow.Now -> {
            fill = null
            ink = runnerColors.text
            edge = runnerColors.text
        }

        is SetRow.Planned -> {
            fill = null
            ink = runnerColors.textSecondary
            edge = runnerColors.outline
        }
    }
    val side = with(LocalDensity.current) { maxOf(DOT, DotNumber.fontSize.toDp() + DOT_PAD * 2) }
    Box(
        Modifier
            .size(side)
            .clip(CircleShape)
            .then(if (fill != null) Modifier.background(fill) else Modifier)
            .then(if (edge != null) Modifier.border(DOT_EDGE, edge, CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text("${row.number}", style = DotNumber, color = ink, textAlign = TextAlign.Center)
    }
}

/** What a logged set was: "10 × 48.5 lb", "8 reps" for bodyweight (a bare number read as nothing), "45 s". */
private fun Strings.loggedText(
    set: PreviousSet,
    context: StepContext,
): String =
    when (set) {
        is PreviousSet.Reps -> {
            val kg = set.weightKg?.takeIf { it > 0 }
            if (kg == null) {
                reps(set.reps)
            } else {
                getString(Res.string.session_setsSheet_loadedSet, "${set.reps}", weightText(kg, context.units))
            }
        }

        is PreviousSet.Hold -> {
            timeText(set.holdSec)
        }

        is PreviousSet.LoadedDistance -> {
            listOfNotNull(
                timeText(set.durationSec),
                set.weightKg?.takeIf { it > 0 }?.let { weightText(it, context.units) },
            ).joinToString(" · ")
        }
    }

/** A set still to do: its load and rep range for reps ("48.5 lb · 8–12"), its target for a hold. */
private fun Strings.plannedText(
    step: WorkStep,
    context: StepContext,
): String =
    if (step is RunnerStep.LoadedDistance) {
        val kg =
            context.snapshot.inputs.weightKg
                .takeIf { it > 0 }
        listOfNotNull(
            getString(Res.string.format_metres, jsNumber(step.distanceMeters)),
            kg?.let {
                weightText(it, context.units)
            },
        ).joinToString(" · ")
    } else if (step is RunnerStep.Reps) {
        val kg =
            context.snapshot.inputs.weightKg
                .takeIf { it > 0 }
        listOfNotNull(kg?.let { weightText(it, context.units) }, repsTargetText(repsTarget(step))).joinToString(" · ")
    } else {
        (step as? RunnerStep.Hold)?.let(::holdTarget)?.let { holdTargetText(it) }.orEmpty()
    }

private val DOT = 28.dp
private val DOT_EDGE = 1.5.dp
private val DOT_PAD = 7.dp
private val DotNumber: TextStyle
    @Composable
    @ReadOnlyComposable
    get() =
        KettleType.smallMedium.copy(
            lineHeight = KettleType.smallMedium.fontSize,
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
        )
