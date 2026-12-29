package com.casco.kettle.shell.runner

import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import com.casco.kettle.domain.CircuitPosition
import com.casco.kettle.domain.Exercise
import com.casco.kettle.domain.LoggedUnit
import com.casco.kettle.domain.PreviousSet
import com.casco.kettle.domain.RepProgression
import com.casco.kettle.domain.RunnerCommand
import com.casco.kettle.domain.RunnerSnapshot
import com.casco.kettle.domain.RunnerState
import com.casco.kettle.domain.RunnerStep
import com.casco.kettle.domain.Session
import com.casco.kettle.domain.SessionEntry
import com.casco.kettle.domain.StepPreview
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.domain.beatsPersonalBest
import com.casco.kettle.domain.canAddSet
import com.casco.kettle.domain.canDropSet
import com.casco.kettle.domain.carriesLoad
import com.casco.kettle.domain.elapsedSec
import com.casco.kettle.domain.holdReadyToProgress
import com.casco.kettle.domain.lastRoundReps
import com.casco.kettle.domain.nextExercise
import com.casco.kettle.domain.offeredLoadKg
import com.casco.kettle.domain.openingLoadKg
import com.casco.kettle.domain.openingLoadedDistanceLoadKg
import com.casco.kettle.domain.previousIntervalEntry
import com.casco.kettle.domain.previousSet
import com.casco.kettle.domain.progressionLoadKg
import com.casco.kettle.domain.remainingSec
import com.casco.kettle.domain.repProgression
import com.casco.kettle.domain.swapChoices
import com.casco.kettle.domain.upcomingPreview
import com.casco.kettle.domain.upcomingStep
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.session_swap_action
import org.jetbrains.compose.resources.stringResource

/** What the number pad is opened for: its label, the value it starts from, and where the value goes. */
data class PadRequest(
    val label: String,
    val seed: Double,
    val allowDecimal: Boolean,
    val unit: String?,
    val confirm: (Double) -> Unit,
)

/** What a step screen shows beside the step: `:shared`'s selectors over the snapshot and the log. */
data class StepReadings(
    val previous: PreviousSet?,
    /** "Try 53.5 lb" (#410): the load double progression suggests, null when there's none worth a tap. */
    val tryKg: Double? = null,
    /**
     * The rep half of double progression on a reps set (#714): the weakest set's aim, or a bodyweight
     * exercise ready for something harder; null with neither. Whether the cue shows is [readyToProgress],
     * which also asks that Swap be offered: read that, not this, for the cue.
     */
    val repProgression: RepProgression? = null,
    /**
     * A bodyweight reps set (#714) or a targeted hold (#732) that reached its top last session, where Swap
     * is offered: the cue names the ladder's next, or opens Swap.
     */
    val readyToProgress: Boolean = false,
    /**
     * An AMRAP's or a for time's entry the last time it was run, for its pace line (#417, #650); null off
     * one, or with no history.
     */
    val lastRun: SessionEntry? = null,
    val beatsBest: Boolean,
    val next: StepPreview?,
    /** A circuit's reps step from round 2: what the member logged last round (#478). */
    val lastRoundReps: Long? = null,
    /** What the step [next] previews opens on, if it's a reps set with a load: the rest's line says it (#473). */
    val nextLoadKg: Double? = null,
    /** The circuit [next] sits in, whose round its line names in place of a set. */
    val nextCircuit: CircuitPosition? = null,
    /**
     * A rest between two sets of one loaded distance, where the next set's load is set while loading
     * (#675): the load on screen carries into that set, so the rest edits it in place.
     */
    val nextSetLoad: Boolean = false,
    val canAddSet: Boolean,
    val canDropSet: Boolean,
    val canSwap: Boolean,
    /**
     * The exercise the one on screen names as its `next:` (#715), when it is ready to progress and Swap is
     * offered: the cue then names it and swaps it in, for this session only.
     */
    val ladderNext: Exercise? = null,
)

/** What a step screen can do: send the service a command, or open something over itself. */
class StepControls(
    val send: (RunnerCommand) -> Unit,
    val open: (Overlay) -> Unit,
    val openPad: (PadRequest) -> Unit,
    val confirmFinish: () -> Unit,
    val minute: MinuteRest,
)

/**
 * An EMOM minute called done (#417), which only the screen knows: [resting] says it was, and [restOut],
 * the minute's Done, says so. The minute still ends on its own clock either way.
 */
class MinuteRest(
    val resting: Boolean,
    val restOut: () -> Unit,
)

/**
 * A step screen's whole input, read at [now], the screen's own second, which only draws: the service
 * owns the time and what it logs.
 */
@Suppress("TooManyFunctions") // one aimed sender per step command, each naming the visit it's for (#613)
class StepContext(
    val snapshot: RunnerSnapshot,
    val now: Long,
    val units: UnitSystem,
    val readings: StepReadings,
    val controls: StepControls,
    /** What Undo would take back, null when it has nothing to: [RunnerView.Running.logged]. */
    val logged: LoggedUnit? = null,
) {
    /** An EMOM minute the user called done: blue until it turns. The screen's alone ([MinuteRest]). */
    val resting: Boolean get() = controls.minute.resting

    val elapsed: Long get() = elapsedSec(snapshot.clock, now)
    val remaining: Double get() = remainingSec(snapshot.clock, now)
    val paused: Boolean get() = snapshot.clock.paused

    /** How much of a countdown is spent, for its [FillBar]: 0 with no end to count to. */
    val spent: Float
        get() = snapshot.clock.stepEndSec.let { if (it > 0) ((it - remaining) / it).toFloat() else 0f }

    fun send(command: RunnerCommand) = controls.send(command)

    /** Log, Done or Skip, aimed at the step on screen so a tap landing as it ends by itself does nothing. */
    fun advance() = send(RunnerCommand.Advance(snapshot.visit))

    /** Back or Undo, aimed likewise: a late one would undo a step the user never saw (#551). */
    fun prev() = send(RunnerCommand.Prev(snapshot.visit))

    /** The rest's +30s and −15s, aimed likewise: a late one would stretch the round after it (#551). */
    fun addRestSeconds(seconds: Double) = send(RunnerCommand.AddRestSeconds(seconds, snapshot.visit))

    /** An AMRAP's round count, aimed likewise: a late one would set the next AMRAP's (#555). */
    fun setRounds(rounds: Long) = send(RunnerCommand.SetRounds(rounds, snapshot.visit))

    /**
     * The step's reps, load and effort, aimed likewise (#556): a late one would edit the next EMOM minute,
     * or the next set where a reps set has no rest after it.
     */
    fun setReps(reps: Long) = send(RunnerCommand.SetReps(reps, snapshot.visit))

    fun setWeight(weightKg: Double) = send(RunnerCommand.SetWeight(weightKg, snapshot.visit))

    fun setRpe(rpe: Double?) = send(RunnerCommand.SetRpe(rpe, snapshot.visit))

    /** Try's or last time's load and reps at once, aimed likewise; the engine adopts the load on log (#410). */
    fun pickLoad(
        weightKg: Double,
        reps: Long,
    ) = send(RunnerCommand.PickLoad(weightKg, reps, snapshot.visit))

    /** An AMRAP's extra reps into the round under way, aimed likewise: a late one would land on the next. */
    fun setExtraReps(extraReps: Long) = send(RunnerCommand.SetExtraReps(extraReps, snapshot.visit))

    /**
     * The Sets sheet's Add set and Remove, and the Swap sheet's pick, aimed likewise (#613): a hold with a
     * range ends by itself with either sheet open on it, and a late one would reshape the next exercise.
     */
    fun addSet() = send(RunnerCommand.AddSet(snapshot.visit))

    fun dropSet() = send(RunnerCommand.DropSet(snapshot.visit))

    fun swap(exercise: Exercise) = send(RunnerCommand.Swap(exercise, snapshot.visit))
}

/** [view] read for its step screen. "Last time" and the PR marker read the log as it stood. */
internal fun stepContext(
    view: RunnerView.Running,
    environment: RunnerEnvironment,
    now: Long,
    controls: StepControls,
): StepContext {
    val snapshot = view.snapshot
    val state = RunnerState(snapshot, view.session)
    val prior = environment.priorSessions
    val upcoming = upcomingStep(snapshot.steps, snapshot.stepIndex)
    val readings =
        StepReadings(
            previous = previousSet(snapshot, prior),
            tryKg =
                offeredLoadKg(
                    (snapshot.step as? RunnerStep.Reps)?.let {
                        progressionLoadKg(
                            it,
                            prior,
                            environment.units,
                            view.plan.loadsSetByProgram,
                            plannedSets(view, it) ?: it.setTotal,
                        )
                    },
                    snapshot.inputs.weightKg,
                    environment.units,
                ),
            repProgression =
                (snapshot.step as? RunnerStep.Reps)?.let {
                    repProgression(it, prior, plannedSets(view, it) ?: it.setTotal)
                },
            lastRun =
                (snapshot.step as? RunnerStep.Interval)
                    ?.takeIf { it.carriesLoad }
                    ?.let { previousIntervalEntry(prior, it.exerciseId) },
            beatsBest = beatsPersonalBest(state, prior, now),
            next = upcomingPreview(snapshot.steps, snapshot.stepIndex),
            lastRoundReps = (snapshot.step as? RunnerStep.Reps)?.let { state.lastRoundReps(it) },
            nextLoadKg =
                when (upcoming) {
                    is RunnerStep.Reps -> state.openingLoadKg(upcoming, view.context)
                    is RunnerStep.LoadedDistance -> state.openingLoadedDistanceLoadKg(upcoming, view.context)
                    else -> null
                },
            nextSetLoad =
                snapshot.step is RunnerStep.Rest &&
                    snapshot.steps.getOrNull(snapshot.stepIndex + 1).let {
                        it is RunnerStep.LoadedDistance && it.memberKey == snapshot.step?.memberKey
                    } &&
                    (snapshot.steps.getOrNull(snapshot.stepIndex - 1) as? RunnerStep.LoadedDistance)?.memberKey ==
                    snapshot.step?.memberKey,
            nextCircuit = upcoming?.circuit,
            canAddSet = canAddSet(snapshot),
            canDropSet = canDropSet(state),
            canSwap = swapChoices(snapshot, view.plan.exercises) != null,
        )
    val ready = readyToProgress(view, readings, prior)
    val withCue =
        readings.copy(readyToProgress = ready, ladderNext = ladderNext(snapshot, ready, view.plan.exercises))
    return StepContext(snapshot, now, environment.units, withCue, controls, view.logged)
}

/**
 * Whether the ready-to-progress cue shows: a bodyweight reps set at the top of its range (#714) or a
 * targeted hold held to its end (#732), and only where Swap is offered, since the cue's fallback opens it.
 */
private fun readyToProgress(
    view: RunnerView.Running,
    readings: StepReadings,
    prior: List<Session>,
): Boolean =
    readings.canSwap &&
        when (val step = view.snapshot.step) {
            is RunnerStep.Reps -> readings.repProgression == RepProgression.ReadyToProgress
            is RunnerStep.Hold -> holdReadyToProgress(step, prior, plannedSets(view, step) ?: step.setTotal)
            else -> false
        }

/** The next rung (#715) of the exercise on screen, only where its ready-to-progress cue shows. */
private fun ladderNext(
    snapshot: RunnerSnapshot,
    ready: Boolean,
    exercises: List<Exercise>,
): Exercise? {
    if (!ready) return null
    return exercises.firstOrNull { it.id == snapshot.step?.exerciseId }?.let { nextExercise(it, exercises) }
}

/**
 * The header's action row (#409), borderless: Sets, which opens the Sets sheet (#410; not in a circuit,
 * where the count is the block's rounds), then Swap. Each its own 48dp target. Nothing to offer draws
 * nothing.
 */
@Composable
internal fun ActionRow(context: StepContext) {
    val readings = context.readings
    if (!readings.canAddSet && !readings.canSwap) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (readings.canAddSet) SetsButton { context.controls.open(Overlay.SETS) }
        if (readings.canSwap) {
            TextControl(
                stringResource(Res.string.session_swap_action),
                { context.controls.open(Overlay.SWAP_PICKER) },
                style = SlotLabel.copy(color = runnerColors.textSecondary),
            )
        }
    }
}
