package com.casco.kettle.domain

import kotlin.math.max

// The session runner's engine: RN's session-runner hook as a headless state machine (#304). The
// service (#305) owns one, feeds it commands with the time, and carries out the effects it returns.
// The UI (#306) observes the state and sends commands. No Android, no I/O and no clock of its own, so
// the tests drive the time. The reasoning behind each rule is in the RN file's comments, which the
// flip release deleted (#308): `git log -S` on a rule's name finds them.

/** The three sounds a session plays, as RN's runner loaded them. */
enum class RunnerCue { TICK, EXERCISE_CHANGE, MILESTONE }

/**
 * What's being entered on the step on screen. [weightKg] 0 is bodyweight, logged as an absent weight.
 * [reps] is an EMOM minute's reps too. [rpe] is the set's effort, null until one is picked: it starts
 * empty on every step (#410), since a value carried from the last set would be logged unasked.
 * [finishedAtSec] is a for time's frozen finish: the elapsed second its last round was tapped, held
 * until Done logs it or Undo takes the round back (#649).
 */
data class StepInputs(
    val reps: Long,
    val weightKg: Double,
    val rpe: Double?,
    val roundsCompleted: Long,
    val extraReps: Long,
    val finishedAtSec: Long? = null,
)

/**
 * Everything a rebuild needs that the session file can't say (#295), and what the state file holds.
 * The work itself is in the session file: [entryIndex] says which entry each member's sets grow.
 *
 * - [workoutBlockCount] is null for an ad-hoc session, which parks past its last step.
 * - [visit] counts re-seeds: it moves whenever the step on screen becomes a different step, which is
 *   also how a command says which step it was aimed at.
 * - [droppedLastSet] holds the members whose last set was zero and so never written, which is how a
 *   rest after it knows not to write onto the set before. The file can't tell.
 * - [updatedAt] is the last transition's time, which a Finish from the recovery prompt and an idle
 *   end ([RunnerCommand.EndIdle]) stamp as the session's end.
 *
 * The circuit position is on the step. Undo and the prior sessions are left out: a rebuild starts with
 * nothing to undo and re-reads the log.
 */
data class RunnerSnapshot(
    val sessionId: String,
    val workoutBlockCount: Int?,
    val steps: List<RunnerStep>,
    val stepIndex: Int,
    val visit: Long,
    val clock: StepClock,
    val inputs: StepInputs,
    val entryIndex: Map<String, Int>,
    val droppedLastSet: Set<String>,
    val swapCount: Int,
    val adhocCount: Int,
    val updatedAt: Long,
) {
    val step: RunnerStep? get() = steps.getOrNull(stepIndex)
    val adhoc: Boolean get() = workoutBlockCount == null
}

/** How [LastCommit] takes a commit back: shrink the member's entry, or remove a one-shot entry. */
enum class UndoKind { MEMBER, ONE_SHOT }

/** What the last advance wrote, for Prev to undo straight after it and no further. */
data class LastCommit(
    val resultingIndex: Int,
    val memberKey: String,
    val kind: UndoKind,
)

/** The state after a commit, and whether it wrote anything. Zero work writes nothing. */
internal data class Committed(
    val state: RunnerState,
    val wrote: Boolean,
)

/** Which cues the step on screen has already had: the last whole second ticked, and the milestone. */
data class CueMarks(
    val second: Long = -1,
    val milestone: Boolean = false,
)

/**
 * The engine's whole state. [snapshot] and [session] change only on transitions, so the UI can
 * observe them; [lastCommit], [cues] and [pickedLoadKg] are kept in memory only.
 *
 * [pickedLoadKg] is the load a [RunnerCommand.PickLoad] set on the reps set on screen, held until that
 * set is logged ([RunnerEffect.AdoptLoad]) or left. In memory only, so a kill between the tap and the
 * log leaves the library as it was (#410).
 */
data class RunnerState(
    val snapshot: RunnerSnapshot,
    val session: Session,
    val finished: Boolean = false,
    val lastCommit: LastCommit? = null,
    val cues: CueMarks = CueMarks(),
    val pickedLoadKg: Double? = null,
)

/**
 * What the service carries out after a transition, in order.
 *
 * - [WriteSession] is the whole file, every commit: write-through, one file per session.
 * - [StepEnded] is a step that ended by itself, with the step it hands over to (null at the end),
 *   for the alert posted while the runner isn't visible (#296).
 * - [SaveSnapshot] writes the state file, at once or, for an input edit, debounced.
 * - [Completed] ends the session: the state file goes and the finish backup runs. [Completed.idle]
 *   is a session that ended by itself, forgotten (#723), which the user is told about.
 * - [AdoptLoad] is a picked load logged with its set: the library takes it as the exercise's target.
 */
sealed interface RunnerEffect {
    data class WriteSession(
        val session: Session,
    ) : RunnerEffect

    data class PlayCue(
        val cue: RunnerCue,
    ) : RunnerEffect

    data class StepEnded(
        val step: RunnerStep,
        val next: RunnerStep?,
    ) : RunnerEffect

    data class SaveSnapshot(
        val debounce: Boolean,
    ) : RunnerEffect

    data class Completed(
        val session: Session,
        val idle: Boolean = false,
    ) : RunnerEffect

    data class AdoptLoad(
        val exerciseId: String,
        val weightKg: Double,
    ) : RunnerEffect
}

data class RunnerTransition(
    val state: RunnerState,
    val effects: List<RunnerEffect>,
)

/**
 * What the UI and the service ask of the engine. [Advance], [TimeUpdate], [Prev], [AddRestSeconds],
 * [Finish], [EndIdle], every [InputEdit] and every [ExerciseEdit] ([AddSet], [DropSet], [Swap],
 * [MoveUp]) name the visit they were aimed at. Any of them aimed at a step already left does nothing,
 * except that a Finish still ends the session but commits nothing for the step that replaced its own. A ticker and a
 * resume can both land on a step that has just ended, and a tap can land just after a step ended by
 * itself; without that, the second of either commits a step nobody performed, a late Back throws away
 * the step just started, a late +30s stretches the round after a rest, a late round, stepper, load or
 * effort edits the next step, and a late added, removed or swapped set reshapes the next exercise.
 *
 * Two are not aimed, since neither does anything to the step it lands on that it wouldn't have done
 * to the one it was sent from: [TogglePause] stops or starts the session's clock, committing nothing
 * and leaving the steps as they are, and [AddExercise] appends to the end of the list.
 */
sealed interface RunnerCommand {
    /** Log the set, Done, Skip, or log the interval: commit the step on screen and move on. */
    data class Advance(
        val visit: Long,
    ) : RunnerCommand

    /** The clock moved: auto-advance and cue, or catch up after a gap. */
    data class TimeUpdate(
        val visit: Long,
    ) : RunnerCommand

    /** Back, or Undo just after a logged set: retract the last commit and step back. */
    data class Prev(
        val visit: Long,
    ) : RunnerCommand

    data object TogglePause : RunnerCommand

    data class AddRestSeconds(
        val seconds: Double,
        val visit: Long,
    ) : RunnerCommand

    /**
     * Commit the step on screen if it is still the one at [visit], then end the session. A rest that
     * ends in the frame before seeds the next set with its target, which nobody did (#319).
     */
    data class Finish(
        val visit: Long,
    ) : RunnerCommand

    /**
     * A forgotten session's end (#723), sent by the host when [idleEndAt] comes round: the session ends
     * at its last activity, with the step on screen not logged. [hiddenSince] and [limitMinutes] are
     * what the host scheduled it from, and the engine checks the deadline again from them, so one
     * landing after the user came back, or the step moved on, does nothing. Plain [Finish] won't do:
     * it commits the step on screen and stamps the time it lands.
     */
    data class EndIdle(
        val visit: Long,
        val hiddenSince: Long,
        val limitMinutes: Int,
    ) : RunnerCommand

    /**
     * An edit to the step on screen. Every one names the [visit] it was aimed at and is refused once that
     * step is gone (#555, #556): an AMRAP's cap and an EMOM's minute end by themselves while a tap is on
     * its way, and a reps set with no rest after it hands straight to the next set, so a late round,
     * stepper, load or effort would otherwise land on the next step.
     */
    sealed interface InputEdit : RunnerCommand {
        val visit: Long
    }

    data class SetReps(
        val reps: Long,
        override val visit: Long,
    ) : InputEdit

    data class SetWeight(
        val weightKg: Double,
        override val visit: Long,
    ) : InputEdit

    /**
     * Last time's set or Try (#410): the reps set on screen takes [weightKg] and [reps] at once, and the
     * engine holds the load until the set is logged with it, when it emits [RunnerEffect.AdoptLoad].
     * Judged here rather than by the sender, so a set logged from the session card adopts as one logged on
     * the phone does, and a log the engine refuses adopts nothing. Refused off a reps step.
     */
    data class PickLoad(
        val weightKg: Double,
        val reps: Long,
        override val visit: Long,
    ) : InputEdit

    /** The set's effort; null clears it, which picking the selected value again does. */
    data class SetRpe(
        val rpe: Double?,
        override val visit: Long,
    ) : InputEdit

    /** An AMRAP's round count, absolute. */
    data class SetRounds(
        val rounds: Long,
        override val visit: Long,
    ) : InputEdit

    data class SetExtraReps(
        val extraReps: Long,
        override val visit: Long,
    ) : InputEdit

    /**
     * An AMRAP's "Round [rounds] done" from a session card, counted only while it is the next round.
     * The visit doesn't move inside an AMRAP, so aiming can't tell a card drawn before the phone counted
     * a round from one drawn after; an absolute [SetRounds] from it would take that round back, or
     * spend the extra reps entered since (#614). Judged here rather than in the receiver, whose view of
     * the count lags the commands already queued ahead of the tap. Known limit, accepted by #614: the
     * phone's AMRAP Undo still sends an absolute [SetRounds], so a card round that lands just before an
     * Undo is taken back by it.
     */
    data class RoundDone(
        val rounds: Long,
        override val visit: Long,
    ) : InputEdit

    /** A change to the step list: [ExerciseEdit]s, aimed at a visit, and [AddExercise], which isn't. */
    sealed interface StepEdit : RunnerCommand

    /**
     * An edit to the exercise on screen, which names the [visit] it was aimed at and is refused once that
     * step is gone (#613): a hold with a range ends by itself at its top while the Sets or Swap sheet is
     * still open on it, and a late tap would otherwise add a set to, drop one from, or swap out the
     * exercise after it.
     */
    sealed interface ExerciseEdit : StepEdit {
        val visit: Long
    }

    data class AddSet(
        override val visit: Long,
    ) : ExerciseEdit

    data class DropSet(
        override val visit: Long,
    ) : ExerciseEdit

    /** [exercise] in place of what's left of the exercise on screen, under a fresh member key. */
    data class Swap(
        val exercise: Exercise,
        override val visit: Long,
    ) : ExerciseEdit

    /**
     * [target], a stop still ahead, done now (#629): its steps move up to the step on screen, and
     * everything from there on follows it in its order. Aimed like an [ExerciseEdit], since the stop was
     * picked from a Coming up sheet drawn against the step on screen.
     */
    data class MoveUp(
        val target: MoveUpTarget,
        override val visit: Long,
    ) : ExerciseEdit

    /**
     * Appends [exercise] to an ad-hoc session, the only way one gets steps. Not aimed: it goes on the
     * end of the list whichever step is on screen, so a late one lands where an early one would have,
     * and on a parked ad-hoc session, with no step to aim at, it is the only way forward.
     */
    data class AddExercise(
        val exercise: Exercise,
    ) : StepEdit
}

private const val SESSION_VERSION = 1L

/**
 * A session's first state, once the count-in is over: the session file is created now, not when the
 * runner opened, so leaving during the count-in writes nothing. Only a [RunnerPlan.Runnable] starts
 * one. [start] supplies the program week the session records; null is the no-params fallback.
 */
fun startRunner(
    plan: RunnerPlan.Runnable,
    start: RunnerStart?,
    now: Long,
    context: RunnerContext = RunnerContext(),
): RunnerTransition {
    val slot = (start as? RunnerStart.Planned)?.params as? SessionParams.ProgramSlot
    val startedAt = isoInstant(now)
    val session =
        Session(
            SESSION_VERSION,
            startedAt.replace(':', '-').replace('.', '-'),
            plan.workout?.id,
            slot?.programId,
            slot?.week,
            slot?.day,
            startedAt,
            endedAt = null,
            entries = emptyList(),
        )
    val snapshot =
        RunnerSnapshot(
            sessionId = session.id,
            workoutBlockCount = plan.workout?.blocks?.size,
            steps = plan.steps,
            stepIndex = 0,
            visit = 0,
            clock = StepClock(now, null, 0, 0.0),
            inputs = StepInputs(0, 0.0, null, 0, 0),
            entryIndex = emptyMap(),
            droppedLastSet = emptySet(),
            swapCount = 0,
            adhocCount = 0,
            updatedAt = now,
        )
    val effects = listOf(RunnerEffect.WriteSession(session), RunnerEffect.SaveSnapshot(debounce = false))
    return RunnerTransition(seeded(RunnerState(snapshot, session), now, context), effects)
}

/**
 * [command] applied to [state] at [now]. A finished session refuses everything, which is what makes
 * a second Finish, or one landing with the last auto-advance, a no-op.
 */
fun reduceRunner(
    state: RunnerState,
    command: RunnerCommand,
    now: Long,
    context: RunnerContext = RunnerContext(),
): RunnerTransition {
    if (state.finished) return unchanged(state)
    val moved =
        when (command) {
            is RunnerCommand.Advance -> {
                val aimed = command.visit == state.snapshot.visit
                if (aimed) advance(state, now) else unchanged(state)
            }

            is RunnerCommand.TimeUpdate -> {
                timeUpdate(state, command.visit, now, context)
            }

            is RunnerCommand.Prev -> {
                val aimed = command.visit == state.snapshot.visit
                if (aimed) goPrev(state) else unchanged(state)
            }

            RunnerCommand.TogglePause -> {
                togglePause(state, now)
            }

            is RunnerCommand.AddRestSeconds -> {
                val aimed = command.visit == state.snapshot.visit
                if (aimed) addRestSeconds(state, command.seconds, now) else unchanged(state)
            }

            is RunnerCommand.Finish, is RunnerCommand.EndIdle -> {
                ended(state, command, now)
            }

            is RunnerCommand.PickLoad -> {
                pickLoad(state, command)
            }

            is RunnerCommand.InputEdit -> {
                editInputs(state, command, now)
            }

            is RunnerCommand.StepEdit -> {
                editSteps(state, command)
            }
        }
    return settled(state, moved, now, context, debounce = command is RunnerCommand.InputEdit)
}

internal fun unchanged(state: RunnerState) = RunnerTransition(state, emptyList())

/**
 * Re-seeds the step on screen when it became a different step, then stamps and saves. Keyed on the
 * step's identity rather than its index, so a swap or an ad-hoc add re-seeds without the index moving,
 * and adding or dropping a set doesn't snap the reps just dialled in back to the target. A transition
 * that only moved [RunnerState.cues] saves nothing.
 */
private fun settled(
    before: RunnerState,
    moved: RunnerTransition,
    now: Long,
    context: RunnerContext,
    debounce: Boolean,
): RunnerTransition {
    val after = moved.state
    val changed = after.snapshot !== before.snapshot || after.session !== before.session
    if (!changed || after.finished) return moved
    // A catch-up seeds each step it crosses at that step's start, and moves the visit when it does.
    val seededAlready = after.snapshot.visit != before.snapshot.visit
    val reseeded =
        if (!seededAlready && stepIdentity(before.snapshot) != stepIdentity(after.snapshot)) {
            seeded(after, now, context)
        } else {
            after
        }
    return RunnerTransition(
        reseeded.copy(snapshot = reseeded.snapshot.copy(updatedAt = now)),
        moved.effects + RunnerEffect.SaveSnapshot(debounce),
    )
}

/**
 * Commits the step on screen and moves on, or completes. An exercise change sounds when the next step
 * is a different member, so on every circuit hand-off but not between sets. An ad-hoc session parks
 * one past its end, where an added exercise's first step lands.
 */
internal fun advance(
    state: RunnerState,
    now: Long,
): RunnerTransition {
    val snapshot = state.snapshot
    val current = snapshot.step ?: return unchanged(state)
    val nextIndex = snapshot.stepIndex + 1
    val next = snapshot.steps.getOrNull(nextIndex)
    val adopt = adopted(state, current)
    val committed = commitStep(state, current, now)
    val undo = undoKind(current)?.takeIf { committed.wrote }
    val after =
        committed.state.copy(
            lastCommit = undo?.let { LastCommit(nextIndex, current.memberKey, it) },
        )
    val effects =
        listOfNotNull(
            RunnerEffect.WriteSession(after.session).takeIf { committed.wrote },
            adopt,
            RunnerEffect
                .PlayCue(
                    RunnerCue.EXERCISE_CHANGE,
                ).takeIf { next != null && next.memberKey != current.memberKey },
        )
    return if (next == null && !snapshot.adhoc) {
        complete(after, effects, now)
    } else {
        RunnerTransition(after.copy(snapshot = after.snapshot.copy(stepIndex = nextIndex)), effects)
    }
}

/** Ends the session at [now]. Earlier writes in the same transition fold into the final one. */
private fun complete(
    state: RunnerState,
    effects: List<RunnerEffect>,
    now: Long,
): RunnerTransition {
    val session = state.session.copy(endedAt = isoInstant(now))
    return RunnerTransition(
        state.copy(session = session, finished = true, lastCommit = null),
        effects.filterNot { it is RunnerEffect.WriteSession } +
            RunnerEffect.WriteSession(session) +
            RunnerEffect.Completed(session),
    )
}

/**
 * Commits the step on screen, read from the state rather than from what any caller last saw, then
 * ends. Not [aimed] means that step began after the Finish was asked, so it ends uncommitted. A
 * loaded-distance set in progress ends uncommitted too: its distance is the plan's, so a set cut short
 * would log the whole distance in part of the time, a false best (#675).
 */
internal fun finish(
    state: RunnerState,
    aimed: Boolean,
    now: Long,
): RunnerTransition {
    val current = state.snapshot.step?.takeIf { aimed && it !is RunnerStep.LoadedDistance }
    val committed = current?.let { commitStep(state, it, now).state } ?: state
    return complete(committed, listOfNotNull(current?.let { adopted(state, it) }), now)
}

/**
 * Back one step, undoing what the last advance wrote if Prev comes straight after it. A second Prev
 * only moves. Prev on the first step keeps its identity, so its clock is not restarted.
 */
private fun goPrev(state: RunnerState): RunnerTransition {
    val snapshot = state.snapshot
    val commit = undoableCommit(state)
    if (commit == null && snapshot.stepIndex == 0) return unchanged(state)
    val undone = commit?.let { undoCommit(state, it).copy(lastCommit = null) } ?: state
    val moved = undone.copy(snapshot = undone.snapshot.copy(stepIndex = max(0, snapshot.stepIndex - 1)))
    return RunnerTransition(moved, listOfNotNull(commit?.let { RunnerEffect.WriteSession(moved.session) }))
}

internal fun editInputs(
    state: RunnerState,
    edit: RunnerCommand.InputEdit,
    now: Long,
): RunnerTransition {
    if (edit.visit != state.snapshot.visit) return unchanged(state)
    val inputs = state.snapshot.inputs
    val edited =
        when (edit) {
            is RunnerCommand.SetReps -> {
                inputs.copy(reps = max(0, edit.reps))
            }

            is RunnerCommand.SetWeight -> {
                inputs.copy(weightKg = max(0.0, edit.weightKg))
            }

            is RunnerCommand.PickLoad -> {
                inputs.copy(weightKg = max(0.0, edit.weightKg), reps = max(0, edit.reps))
            }

            is RunnerCommand.SetRpe -> {
                inputs.copy(rpe = edit.rpe)
            }

            // A round counted, or taken back, spends the reps entered into the one under way (#417's
            // review): kept, they would be logged as reps into the next round as well.
            is RunnerCommand.SetRounds -> {
                inputs.copy(roundsCompleted = max(0, edit.rounds), extraReps = 0)
            }

            is RunnerCommand.SetExtraReps -> {
                inputs.copy(extraReps = max(0, edit.extraReps))
            }

            is RunnerCommand.RoundDone -> {
                inputs.heldUndone(edit.rounds) ?: inputs.roundDone(edit.rounds)
            }
        }
    val forTime = (state.snapshot.step as? RunnerStep.Interval)?.takeIf { it.variant == IntervalVariant.FOR_TIME }
    return when {
        forTime != null -> forTimeEdited(state, forTime, edited, now)
        edited == inputs -> unchanged(state)
        else -> RunnerTransition(state.copy(snapshot = state.snapshot.copy(inputs = edited)), emptyList())
    }
}

/** [rounds] counted, spending the extra reps as [RunnerCommand.SetRounds] does, if it is the next round. */
private fun StepInputs.roundDone(rounds: Long) =
    if (roundsCompleted == rounds - 1) copy(roundsCompleted = rounds, extraReps = 0) else this
