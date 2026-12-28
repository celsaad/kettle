package com.casco.kettle.shell.runner

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.CircuitMember
import com.casco.kettle.domain.MoveUpTarget
import com.casco.kettle.domain.RunnerCommand
import com.casco.kettle.domain.RunnerPlan
import com.casco.kettle.domain.SessionEntry
import com.casco.kettle.domain.WorkoutBlock
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Coming up as a subway map (#415). In `pt`, as [RunnerScreenTest] is. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-w411dp-h891dp")
class RunnerComingUpTest : RunnerScreenHarness() {
    /** Only the stop on screen says "Alvo" (#479): an exercise ahead gives its sets and the number alone. */
    @Test
    fun `an exercise ahead reads its sets and reps with no target word`() {
        val two = plan(block(plank), block(squat))
        show(running(two))
        button("Pernas").performClick()
        compose.onNodeWithText("Agachamento · 2 séries · 5 repetições").assertExists()
        compose.onNodeWithText("alvo", substring = true).assertDoesNotExist()
    }

    @Test
    fun `a done exercise reads as one line of what was logged, and the next is the stop on screen`() {
        val two = plan(block(squat), block(plank))
        // Both squat sets, the second at 7 reps, and the rest between: the plank on screen.
        val state =
            started(two)
                .advanced()
                .advanced()
                .withReps(7)
                .advanced()
        show(running(two, state))
        button("Pernas").performClick()
        compose.onNodeWithText("2 de 4 etapas concluídas").assertExists()
        compose.onNodeWithText("Agachamento · 2 séries · 5, 7").assertExists()
        compose.onNodeWithText("Prancha").assertExists()
        compose.onNodeWithText("Fim do treino").assertExists()
    }

    @Test
    fun `the circuit you're in is a loop with its round, its rests, each member and the rounds after`() {
        val circuit =
            WorkoutBlock.Circuit(
                rounds = 3,
                restBetweenExercisesSec = null,
                restBetweenRoundsSec = 60.0,
                members = listOf(CircuitMember(squat.id), CircuitMember(plank.id)),
            )
        val loop = plan(circuit)
        show(running(loop, started(loop).advanced()))
        button("Pernas").performClick()
        compose.onNodeWithText("Circuito · rodada 1 de 3").assertExists()
        compose.onNodeWithText("Sem descanso entre os exercícios · 1:00 após cada rodada").assertExists()
        compose.onNodeWithText("Agachamento · 5 repetições").assertExists()
        compose.onNodeWithText("Agora").assertExists()
        // The stop on screen says "Alvo"; the circuit's last round ends the workout, which End says (#479).
        compose.onNodeWithText("Alvo 0:20–0:30").assertExists()
        compose.onNodeWithText("Depois, rodadas 2–3: os 2 de novo").assertExists()
        compose.onNodeWithText("Após a rodada 3").assertExists()
    }

    /**
     * A circuit's own name in the word "Circuito"'s place (#699), verbatim and untranslated, and an unnamed
     * one as it always read: the loop you're in, and a circuit ahead.
     */
    @Test
    fun `a named circuit reads its name where an unnamed one reads Circuito`() {
        val members = listOf(CircuitMember(squat.id), CircuitMember(plank.id))
        val loop =
            plan(
                WorkoutBlock.Circuit(rounds = 2, members = members),
                WorkoutBlock.Circuit(rounds = 2, members = members, name = "Finisher"),
            )
        show(running(loop, started(loop).advanced()))
        button("Pernas").performClick()
        compose.onNodeWithText("Circuito · rodada 1 de 2").assertExists()
        compose.onNodeWithText("Finisher · 2 rodadas · Agachamento · Prancha").assertExists()
    }

    /** From round 2 the stop on screen adds last round's reps, as its screen does; what's ahead has no "alvo". */
    @Test
    fun `a circuit's second round says last round's reps on Now, and the stops ahead their numbers alone`() {
        val circuit =
            WorkoutBlock.Circuit(rounds = 2, members = listOf(CircuitMember(squat.id), CircuitMember(plank.id)))
        val loop = plan(circuit)
        show(running(loop, started(loop).advanced().advanced()))
        button("Pernas").performClick()
        compose.onNodeWithText("Alvo 5 · rodada 1: 5").assertExists()
        compose.onNodeWithText("Prancha · isometria 0:20–0:30").assertExists()
        compose.onNodeWithText("alvo", substring = true).assertDoesNotExist()
    }

    @Test
    fun `on a rest between moves the next move is Now, and no round rest leaves only the moves`() {
        val circuit =
            WorkoutBlock.Circuit(
                rounds = 2,
                restBetweenExercisesSec = 15.0,
                members = listOf(CircuitMember(squat.id), CircuitMember(plank.id)),
            )
        val loop = plan(circuit)
        // The squat logged: the rest before the plank on screen.
        show(running(loop, started(loop).advanced()))
        button("Pernas").performClick()
        compose.onNodeWithText("0:15 entre os exercícios").assertExists()
        compose.onNodeWithText("Agora").assertExists()
    }

    @Test
    fun `an exercise that logged nothing is ticked off without a count of work it didn't do`() {
        val two = plan(block(squat), block(plank))
        // Both squat sets at 0 reps, which logs no entry: the exercise skipped.
        val state =
            started(two)
                .withReps(0)
                .advanced()
                .advanced()
                .withReps(0)
                .advanced()
        show(running(two, state))
        button("Pernas").performClick()
        compose.onNodeWithText("Agachamento").assertExists()
        compose.onNodeWithText("Agachamento · 2 séries", substring = true).assertDoesNotExist()
    }

    @Test
    fun `a rest block is a tick on the line`() {
        val rested = plan(block(squat), block(rest), block(plank))
        show(running(rested))
        button("Pernas").performClick()
        compose.onNodeWithText("Descanso 1:00").assertExists()
    }

    /** Doing a stop out of order (#629): only what's ahead is a button, named by what a tap does. */
    @Test
    fun `an exercise ahead is a button that does it now, and the sheet closes on the tap`() {
        val rested = plan(block(squat), block(rest), block(plank))
        val state = started(rested)
        show(running(rested, state))
        button("Pernas").performClick()
        compose.onNodeWithText(HINT).assertExists()
        // The stop on screen and the rest tick aren't buttons: only the plank says what a tap does.
        compose.onAllNodes(hasClickLabel(DO_IT_NOW)).assertCountEquals(1)
        val plankStop = compose.onNode(hasText("Prancha", substring = true) and isButton)
        plankStop.assert(hasClickLabel(DO_IT_NOW)).assertHeightIsAtLeast(48.dp)

        plankStop.performClick()

        assertEquals(RunnerCommand.MoveUp(MoveUpTarget.Member("2"), state.snapshot.visit), sent.last())
        compose.onAllNodesWithText(HINT).assertCountEquals(0)
    }

    /** A set logged, then another exercise tapped: the set stays logged and the rest of the exercise waits behind. */
    @Test
    fun `after a logged set, tapping another exercise does it now and keeps the set`() {
        val two = plan(block(squat), block(plank))
        // A squat set of 7 logged: the rest before set 2 on screen.
        val logged = started(two).withReps(7).advanced()
        show(running(two, logged))
        button("Pernas").performClick()

        compose.onNode(hasText("Prancha", substring = true) and isButton).performClick()

        val move = sent.last()
        assertEquals(RunnerCommand.MoveUp(MoveUpTarget.Member("1"), logged.snapshot.visit), move)
        val moved = logged.after(move)
        assertEquals(
            listOf(listOf(7L)),
            moved.session.entries.map {
                (it as SessionEntry.Reps).sets.map { set ->
                    set.reps
                }
            },
        )
        show(running(two, moved))
        compose.onNodeWithText("Prancha", useUnmergedTree = true).assertExists()
        button("Pernas").performClick()
        // The set logged is ticked off, the plank is Now, and the squat's last set waits behind it.
        compose.onNodeWithText("1 de 4 etapas concluídas").assertExists()
        compose.onNodeWithText("Agachamento · 1 série · 7").assertExists()
        compose.onNodeWithText("Agachamento · 1 série · 5 repetições").assertExists()
    }

    /** An ad-hoc session's last stop has no gap below it, so its words alone fall short and the floor holds it. */
    @Test
    fun `a stop ahead is the target's height even as the last stop of an ad-hoc session`() {
        val adhoc = RunnerPlan.Runnable(null, exercises, emptyList())
        show(running(adhoc, started(adhoc).after(RunnerCommand.AddExercise(squat), RunnerCommand.AddExercise(plank))))
        button("Sessão avulsa").performClick()

        compose.onNode(hasText("Prancha", substring = true) and isButton).assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun `inside a circuit nothing can be tapped, and the hint says nothing`() {
        val circuit =
            WorkoutBlock.Circuit(rounds = 2, members = listOf(CircuitMember(squat.id), CircuitMember(plank.id)))
        val then = plan(circuit, block(bench))
        show(running(then))
        button("Pernas").performClick()
        compose.onNodeWithText("Supino", substring = true).assertExists()
        compose.onAllNodes(hasClickLabel(DO_IT_NOW)).assertCountEquals(0)
        compose.onAllNodesWithText(HINT).assertCountEquals(0)
    }

    private fun hasClickLabel(label: String) =
        SemanticsMatcher("click label is $label") { it.config.getOrNull(SemanticsActions.OnClick)?.label == label }

    private companion object {
        const val HINT = "Toque em um exercício para fazê-lo agora"
        const val DO_IT_NOW = "Fazer agora"
    }
}
