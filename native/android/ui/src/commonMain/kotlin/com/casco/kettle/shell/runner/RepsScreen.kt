package com.casco.kettle.shell.runner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.casco.kettle.domain.PreviousSet
import com.casco.kettle.domain.RepProgression
import com.casco.kettle.domain.RunnerStep
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.domain.fromDisplayWeight
import com.casco.kettle.domain.jsNumber
import com.casco.kettle.domain.repsFromLastTime
import com.casco.kettle.domain.repsTarget
import com.casco.kettle.domain.toDisplayWeight
import com.casco.kettle.domain.weightStep
import com.casco.kettle.shell.i18n.strings
import com.casco.kettle.shell.i18n.weightText
import com.casco.kettle.shell.i18n.weightUnit
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.shell.theme.TypeIcon
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.common_decrease
import com.casco.kettle.ui.res.common_increase
import com.casco.kettle.ui.res.icon_add
import com.casco.kettle.ui.res.icon_check
import com.casco.kettle.ui.res.icon_remove
import com.casco.kettle.ui.res.session_reps_addLoad
import com.casco.kettle.ui.res.session_reps_adoptPrevious
import com.casco.kettle.ui.res.session_reps_bodyweightAbbr
import com.casco.kettle.ui.res.session_reps_decreaseLoad
import com.casco.kettle.ui.res.session_reps_effortLabel
import com.casco.kettle.ui.res.session_reps_increaseLoad
import com.casco.kettle.ui.res.session_reps_lastRound
import com.casco.kettle.ui.res.session_reps_loadAccessibilityBodyweight
import com.casco.kettle.ui.res.session_reps_loadAccessibilityHeaded
import com.casco.kettle.ui.res.session_reps_loadAccessibilityWeighted
import com.casco.kettle.ui.res.session_reps_loadLabel
import com.casco.kettle.ui.res.session_reps_logSet
import com.casco.kettle.ui.res.session_reps_repsDone
import com.casco.kettle.ui.res.session_reps_repsDoneAccessibility
import com.casco.kettle.ui.res.session_reps_repsDoneAimTarget
import com.casco.kettle.ui.res.session_reps_repsDoneTarget
import com.casco.kettle.ui.res.session_reps_repsLabel
import com.casco.kettle.ui.res.session_reps_tryLoad
import com.casco.kettle.ui.res.units_kgSpoken
import com.casco.kettle.ui.res.units_lbSpoken
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToLong

/**
 * Reps: no clock, so no Pause. The numerals open the pad and the −/+ nudge; the load is in the user's
 * own unit, stored in kilograms, and bottoms out at 0, which logs as bodyweight.
 */
@Composable
internal fun RepsScreen(
    step: RunnerStep.Reps,
    context: StepContext,
) {
    val readings = context.readings
    val inCircuit = step.circuit != null
    StepLayout(
        // From 840dp the exercise, its load and Log set go left of the counter (#684).
        split = true,
        top = {
            val strings = strings()
            StepHeader(
                strings.stepLabel(step, context.snapshot.inputs),
                step.exerciseName,
                strings.circuitSpoken(step),
            )
            // In a short room the load comes straight after the name, ahead of Sets, Swap and the note
            // (#721): at 320×480dp and 200% text, Log set on its own line over Back left the scroll room
            // for those alone, and the load and its −/+ started under the bottom row.
            val short = LocalShortStep.current
            if (!short) {
                ActionRow(context)
                StepNotes(step.notes)
            }
            // The canvas's order (#410): the load leads, as the larger number, with last time and the
            // next load to try right under it; the reps are counted below.
            Column(
                Modifier.padding(top = if (short) 0.dp else Spacing.two),
                verticalArrangement = Arrangement.spacedBy(Spacing.one),
            ) {
                // A circuit's bodyweight member has no load row (#478), only a way to add one (#521); a
                // weighted one keeps it.
                val load = loadVisibility(step, context)
                when {
                    !inCircuit || load.visible -> LoadControl(context)
                    else -> OutlinedPill(stringResource(Res.string.session_reps_addLoad), load.reveal)
                }
                LastTimeRow(step, context)
            }
            if (short) {
                ActionRow(context)
                StepNotes(step.notes)
            }
        },
        middle = {
            RepsCounter(step, context)
            // What the member did last round, the reference a circuit moves by (#478).
            readings.lastRoundReps?.let { reps ->
                val round = (step.circuit?.round ?: 1) - 1
                Secondary(stringResource(Res.string.session_reps_lastRound, "$reps", "$round"))
            }
        },
        controls = {
            // No effort in a circuit, as the board draws it (#478): it moves too fast for one per member.
            if (!inCircuit) EffortTrack(context)
        },
        bottom = {
            BottomRow(
                RowAction(
                    stringResource(Res.string.session_reps_logSet),
                    null,
                    context::advance,
                ),
                back = { context.prev() },
            )
        },
    )
}

private fun spokenUnit(units: UnitSystem) =
    if (units ==
        UnitSystem.IMPERIAL
    ) {
        Res.string.units_lbSpoken
    } else {
        Res.string.units_kgSpoken
    }

/**
 * Last time's set as a plain line, adopting it with a tap (there's nothing to take from a bodyweight
 * set), the record badge beside it, and "Try 53.5 lb" at the end when double progression has one
 * (#410). Last time sets this set's load and its reps capped at the top of the range; Try sets its load
 * and drops the reps to the bottom of the range, as adding load does. The library takes the load only
 * once the set is logged. A bodyweight exercise at the top has "Ready to progress" there instead (#714).
 */
@Composable
private fun LastTimeRow(
    step: RunnerStep.Reps,
    context: StepContext,
) {
    val strings = strings()
    val previous = context.readings.previous as? PreviousSet.Reps
    val text = previous?.let { strings.previousSetText(it, context.units) }
    val kg = previous?.weightKg?.takeIf { it > 0 }
    val tryKg = context.readings.tryKg
    // Bodyweight at the top of the range, in Try's place, which it never shares (#714): it names the
    // exercise's next (#715) and swaps it in, or, with none, opens Swap. Away where Swap isn't offered.
    val ready = context.readings.readyToProgress
    if (text == null && tryKg == null && !ready) return
    val adopt: (@Composable () -> Unit)? =
        if (previous != null && text != null && kg != null) {
            {
                TextControl(
                    text,
                    { context.pickLoad(kg, repsFromLastTime(step, previous.reps)) },
                    Modifier.hang(start = Spacing.two),
                    style = KettleType.small.copy(color = runnerColors.textSecondary),
                    description =
                        stringResource(
                            Res.string.session_reps_adoptPrevious,
                            stringResource(spokenUnit(context.units)),
                            jsNumber(toDisplayWeight(kg, context.units)),
                        ),
                )
            }
        } else {
            null
        }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.two)) {
        Box(Modifier.weight(1f)) { PreviousRow(text, context.readings.beatsBest, adopt) }
        if (tryKg != null) {
            OutlinedPill(
                stringResource(Res.string.session_reps_tryLoad, strings.weightText(tryKg, context.units)),
                { context.pickLoad(tryKg, step.targetReps) },
            )
        }
        if (ready) ProgressCue(context)
    }
}

@Composable
private fun RepsCounter(
    step: RunnerStep.Reps,
    context: StepContext,
) {
    val strings = strings()
    val reps = context.snapshot.inputs.reps
    val label = stringResource(Res.string.session_reps_repsLabel)
    val padLabel = stringResource(Res.string.session_reps_repsDone)
    val set = { value: Long -> context.setReps(maxOf(0, value)) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // The target above the stepper, as the canvas draws it, not inside it: between − and + it widened the
        // middle with the text size and, at 2× on the AVD, crushed + into a sliver at the screen's edge.
        // The weakest set's aim rides in the target line (#714) rather than on a row of its own: the
        // runner doesn't scroll, and a new row could push the counter or Log set off a phone's screen.
        val target = repsTargetText(repsTarget(step))
        val aim = context.readings.repProgression as? RepProgression.Aim
        Secondary(
            aim?.let { stringResource(Res.string.session_reps_repsDoneAimTarget, "${it.reps}", target) }
                ?: stringResource(Res.string.session_reps_repsDoneTarget, target),
            Modifier.padding(bottom = REPS_LABEL_GAP),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(STEPPER_GAP)) {
            SymbolButton(Res.drawable.icon_remove, stringResource(Res.string.common_decrease, label), {
                set(reps - 1)
            }, look = SymbolLook.Big)
            Column(
                Modifier
                    .sizeIn(minWidth = MinTarget, minHeight = MinTarget)
                    .clickable(role = Role.Button) {
                        context.controls.openPad(
                            PadRequest(padLabel, reps.toDouble(), false, null) { set(it.roundToLong()) },
                        )
                    }.semantics {
                        contentDescription =
                            strings.getString(Res.string.session_reps_repsDoneAccessibility, "$reps")
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Numeral("$reps", REPS_NUMERAL)
            }
            SymbolButton(Res.drawable.icon_add, stringResource(Res.string.common_increase, label), {
                set(reps + 1)
            }, look = SymbolLook.Big)
        }
    }
}

/**
 * The load (#410): the larger number, 40sp with its unit, under a "Load" line, between the canvas's
 * rounded −/+ squares. The number opens the pad; the load is in the user's own unit, stored in kilograms,
 * and bottoms out at 0, which logs as bodyweight. [heading] replaces "Load" where the control sets something
 * else's, the rest screen's "Next set's load" (#675), and is said before the load.
 */
@Composable
internal fun LoadControl(
    context: StepContext,
    heading: String? = null,
) {
    val units = context.units
    val kg = context.snapshot.inputs.weightKg
    val display = toDisplayWeight(kg, units)
    val unit = stringResource(weightUnit(units))
    val padLabel = heading ?: stringResource(Res.string.session_reps_loadLabel)
    val load =
        if (kg > 0) {
            stringResource(
                Res.string.session_reps_loadAccessibilityWeighted,
                stringResource(spokenUnit(units)),
                jsNumber(display),
            )
        } else {
            stringResource(Res.string.session_reps_loadAccessibilityBodyweight)
        }
    // Each locale punctuates the join: Japanese takes 、 where English takes a comma.
    val description = heading?.let { stringResource(Res.string.session_reps_loadAccessibilityHeaded, it, load) } ?: load
    val set = { value: Double -> context.setWeight(fromDisplayWeight(maxOf(0.0, value), units)) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.two)) {
        SymbolButton(Res.drawable.icon_remove, stringResource(Res.string.session_reps_decreaseLoad), {
            set(display - weightStep(units))
        }, look = SymbolLook.Load)
        Column(
            Modifier
                .weight(1f)
                .heightIn(min = MinTarget)
                .clickable(
                    role = Role.Button,
                ) { context.controls.openPad(PadRequest(padLabel, display, true, unit, set)) }
                .semantics(mergeDescendants = true) { contentDescription = description },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Secondary(padLabel)
            Text(
                if (kg > 0) {
                    buildAnnotatedString {
                        append(jsNumber(display))
                        withStyle(
                            SpanStyle(fontSize = LOAD_UNIT, color = runnerColors.textSecondary),
                        ) { append(" $unit") }
                    }
                } else {
                    AnnotatedString(stringResource(Res.string.session_reps_bodyweightAbbr))
                },
                style = KettleType.title,
                color = runnerColors.text,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
        SymbolButton(Res.drawable.icon_add, stringResource(Res.string.session_reps_increaseLoad), {
            set(display + weightStep(units))
        }, look = SymbolLook.Load)
    }
}

/**
 * The set's effort, 6 to 10, optional (#410): one outlined track, empty until a value is picked. The
 * picked one is outlined with a check rather than filled, so it can't be taken for the main action, and
 * picking it again clears it: "I didn't mean to rate this" is one tap. A radio group to a reader, each
 * option named by its own number, so Voice Control's "tap 9" matches the screen; the "Effort ·
 * optional" line read just before the group says what the numbers are.
 */
@Composable
private fun EffortTrack(context: StepContext) {
    val picked = context.snapshot.inputs.rpe
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.one)) {
        Secondary(stringResource(Res.string.session_reps_effortLabel))
        Row(
            Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .clip(TrackShape)
                .border(SLOT_BORDER, runnerColors.outline, TrackShape)
                .selectableGroup(),
        ) {
            EFFORT_OPTIONS.forEachIndexed { index, option ->
                if (index > 0) Box(Modifier.fillMaxHeight().width(1.dp).background(runnerColors.border))
                EffortOption(option, option == picked, Modifier.weight(1f)) {
                    context.setRpe(if (option == picked) null else option)
                }
            }
        }
    }
}

@Composable
private fun EffortOption(
    option: Double,
    selected: Boolean,
    modifier: Modifier,
    pick: () -> Unit,
) {
    Box(
        modifier
            .heightIn(min = MinTarget)
            .selectable(selected = selected, role = Role.RadioButton, onClick = pick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            (if (selected) Modifier.border(SLOT_BORDER, runnerColors.text, PickedShape) else Modifier)
                .padding(horizontal = Spacing.two, vertical = Spacing.one),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.half),
        ) {
            if (selected) TypeIcon(Res.drawable.icon_check, KettleType.small, runnerColors.text)
            Text(jsNumber(option), style = SlotLabel, color = runnerColors.text)
        }
    }
}

/** The canvas's effort scale: the top half of RPE, where a set worth rating sits. */
private const val EFFORT_LOW = 6
private const val EFFORT_HIGH = 10
private val EFFORT_OPTIONS = (EFFORT_LOW..EFFORT_HIGH).map(Int::toDouble)
private val TrackShape = RoundedCornerShape(14.dp)
private val PickedShape = RoundedCornerShape(10.dp)
private val REPS_NUMERAL = 96.sp
private val STEPPER_GAP = 22.dp
private val REPS_LABEL_GAP = 6.dp
private val LOAD_UNIT = 18.sp

/** Whether a circuit member's load control is on screen, and the way to put it there. */
private class LoadVisibility(
    val visible: Boolean,
    val reveal: () -> Unit,
)

/**
 * Whether a circuit member shows its load: once it has a load, planned or set on this set, or Add load
 * was tapped, it keeps the control for the rest of the visit. Read live, − down to 0 took the row away
 * under the finger and slid last time's adopt into its place, where the next tap brought it back.
 */
@Composable
private fun loadVisibility(
    step: RunnerStep.Reps,
    context: StepContext,
): LoadVisibility {
    val shown = remember(context.snapshot.visit) { mutableStateOf(false) }
    val loaded = (step.targetWeightKg ?: 0.0) > 0 || context.snapshot.inputs.weightKg > 0
    if (loaded && !shown.value) SideEffect { shown.value = true }
    return LoadVisibility(loaded || shown.value) { shown.value = true }
}
