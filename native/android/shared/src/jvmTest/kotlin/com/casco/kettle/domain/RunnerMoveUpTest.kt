package com.casco.kettle.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

/**
 * Doing an exercise out of order (#629): the stop tapped on Coming up moves up to the step on screen,
 * and everything from there on, the exercise you were on included, follows it in its order. A move, not
 * a jump, so "done" still means "before the step on screen".
 */
class RunnerMoveUpTest {
    /** The steps from the one on screen on, as "<name> <set>" for work and "rest" for a rest. */
    private fun Runner.ahead() =
        snapshot.steps.drop(index).map {
            when (it) {
                is WorkStep -> "${it.exerciseName} ${it.setIndex}"
                is RunnerStep.Rest -> "rest"
            }
        }

    @Test
    fun `a plain exercise ahead moves to the step on screen, and the rest follow it in order`() {
        val runner = Runner(workoutOf(single("pullups"), single("lsit"), single("dips")))

        runner.moveUp(MoveUpTarget.Member("2"))

        assertEquals(
            listOf(
                "Dips 1",
                "Dips 2",
                "Dips 3",
                "Pull-ups 1",
                "rest",
                "Pull-ups 2",
                "rest",
                "Pull-ups 3",
                "L-Sit 1",
                "rest",
                "L-Sit 2",
                "rest",
                "L-Sit 3",
            ),
            runner.ahead(),
        )
        assertEquals(0, runner.index)
    }

    @Test
    fun `mid-exercise, what's left of it comes straight after the exercise moved up`() {
        val runner = Runner(workoutOf(single("pullups"), single("lsit"), single("dips")))
        runner.advance() // set 1 logged: on the rest before set 2
        runner.advance() // on set 2

        runner.moveUp(MoveUpTarget.Member("2"))

        assertEquals(
            listOf("Dips 1", "Dips 2", "Dips 3", "Pull-ups 2", "rest", "Pull-ups 3") + lsit,
            runner.ahead(),
        )
    }

    @Test
    fun `on a rest between sets, the exercise moved up starts now and the rest goes with its own sets`() {
        val runner = Runner(workoutOf(single("pullups"), single("lsit"), single("dips")))
        runner.advance() // set 1 logged: on the rest before set 2
        assertTrue(runner.step is RunnerStep.Rest)

        runner.moveUp(MoveUpTarget.Member("2"))

        assertEquals(
            listOf("Dips 1", "Dips 2", "Dips 3", "rest", "Pull-ups 2", "rest", "Pull-ups 3") + lsit,
            runner.ahead(),
        )
        // The rest is its full length again when it comes round.
        repeat(3) { runner.advance() }
        assertEquals(90.0, runner.remaining())
    }

    @Test
    fun `a circuit ahead moves up whole`() {
        val runner = Runner(workoutOf(single("lsit"), circuitOf("pullups", "dips")))

        runner.moveUp(MoveUpTarget.Circuit(1))

        assertEquals(
            listOf("Pull-ups 1", "Dips 1", "Pull-ups 2", "Dips 2") + lsit,
            runner.ahead(),
        )
    }

    @Test
    fun `a queued exercise in an ad-hoc session moves up the same way`() {
        val runner = Runner(null)
        runner.send(RunnerCommand.AddExercise(runner.exercise("lsit")))
        runner.send(RunnerCommand.AddExercise(runner.exercise("dips")))

        runner.moveUp(MoveUpTarget.Member("adhoc1"))

        assertEquals(listOf("Dips 1", "Dips 2", "Dips 3") + lsit, runner.ahead())
    }

    @Test
    fun `the exercise moved up opens on its own targets, with a fresh clock and visit`() {
        val runner = Runner(workoutOf(single("pullups"), single("dips")))
        runner.reps(4)
        runner.weight(30.0)
        runner.tick(5)
        val visit = runner.snapshot.visit

        runner.moveUp(MoveUpTarget.Member("1"))

        assertEquals(8L, runner.inputs.reps)
        assertEquals(0.0, runner.inputs.weightKg)
        assertEquals(0L, runner.elapsed())
        assertNotEquals(visit, runner.snapshot.visit)
    }

    @Test
    fun `sounds the exercise change, and writes nothing to the session`() {
        val runner = Runner(workoutOf(single("pullups"), single("dips")))
        runner.advance()
        runner.clearEffects()

        val transition = runner.moveUp(MoveUpTarget.Member("1"))

        assertEquals(1, runner.cues(RunnerCue.EXERCISE_CHANGE))
        assertTrue(transition.effects.none { it is RunnerEffect.WriteSession })
    }

    @Test
    fun `the step on screen isn't logged, and starts over when it comes round`() {
        val runner = Runner(workoutOf(single("lsit"), single("dips")))
        runner.tick(10)

        runner.moveUp(MoveUpTarget.Member("1"))
        repeat(3) { runner.advance() } // the three sets of dips

        assertEquals(null, runner.entry<SessionEntry.TimedHold>("lsit"))
        assertEquals("L-Sit 1", runner.ahead().first())
        assertEquals(0L, runner.elapsed())
    }

    @Test
    fun `Back straight after a move still takes back the set logged before it`() {
        val runner = Runner(workoutOf(single("pullups"), single("dips")))
        runner.advance() // set 1 logged: on the rest

        runner.moveUp(MoveUpTarget.Member("1"))
        runner.prev()

        assertEquals(0, runner.repsEntry("pullups")?.sets?.size ?: 0)
        assertEquals("Pull-ups 1", runner.ahead().first())
    }

    @Test
    fun `refuses a move aimed at a step since left, and keeps what Back would take back`() {
        val runner = Runner(workoutOf(single("plank"), single("dips")))
        val visit = runner.snapshot.visit
        runner.tick(25) // the hold ends by itself at the top of its range
        val before = runner.state

        runner.moveUp(MoveUpTarget.Member("1"), visit)

        assertSame(before, runner.state)
    }

    @Test
    fun `refuses the exercise on screen, one already done, and one that isn't in the session`() {
        val runner = Runner(workoutOf(single("dips"), single("pullups"), single("lsit")))
        repeat(3) { runner.advance() } // dips done: on pull-ups
        runner.advance() // a pull-ups set logged, so Back has something to take back
        val before = runner.state
        assertNotNull(before.lastCommit)

        for (target in listOf("1", "0", "9").map { MoveUpTarget.Member(it) } + MoveUpTarget.Circuit(0)) {
            runner.moveUp(target)
            assertSame(before, runner.state, "$target")
        }
    }

    @Test
    fun `refuses one member out of a circuit`() {
        val runner = Runner(workoutOf(single("lsit"), circuitOf("pullups", "dips")))
        val before = runner.state

        runner.moveUp(MoveUpTarget.Member("1:1"))

        assertSame(before, runner.state)
    }

    @Test
    fun `refuses any move while the step on screen is in a circuit`() {
        val runner = Runner(workoutOf(circuitOf("pullups", "dips"), single("lsit")))
        val before = runner.state

        runner.moveUp(MoveUpTarget.Member("1"))

        assertSame(before, runner.state)
    }

    @Test
    fun `a parked ad-hoc session has nothing to move`() {
        val runner = Runner(null)
        val before = runner.state

        runner.moveUp(MoveUpTarget.Member("adhoc0"))

        assertSame(before, runner.state)
    }

    private fun Runner.repsEntry(exerciseId: String) = entry<SessionEntry.Reps>(exerciseId)

    private val lsit = listOf("L-Sit 1", "rest", "L-Sit 2", "rest", "L-Sit 3")

    /** Which stops Coming up lets you tap, and what each sends: the engine refuses anything else. */
    @Nested
    inner class OnComingUp {
        private fun Runner.targets() =
            comingUpTimeline(snapshot.steps, index).stops.map {
                when (it) {
                    is TimelineStop.Exercise -> "${it.step.exerciseName} ${it.state.json} ${it.moveUp}"
                    is TimelineStop.Circuit -> "circuit ${it.state.json} ${it.moveUp}"
                    is TimelineStop.Rest -> "rest ${it.state.json}"
                    is TimelineStop.Loop -> "loop"
                }
            }

        @Test
        fun `only the exercises and circuits ahead can be tapped`() {
            val runner =
                Runner(workoutOf(single("dips"), single("pullups"), single("rest"), circuitOf("lsit", "plank")))
            repeat(3) { runner.advance() } // dips done: on pull-ups

            assertEquals(
                listOf(
                    "Dips done null",
                    "Pull-ups now null",
                    "rest next",
                    "circuit next Circuit(blockIndex=3)",
                ),
                runner.targets(),
            )
        }

        @Test
        fun `nothing can be tapped while the step on screen is in a circuit`() {
            val runner = Runner(workoutOf(circuitOf("lsit", "plank"), single("dips"), circuitOf("pullups", "dips")))

            assertEquals(listOf("loop", "Dips next null", "circuit next null"), runner.targets())
        }

        @Test
        fun `after a move, the stop moved up is Now and what it displaced can be moved back up`() {
            val runner = Runner(workoutOf(single("pullups"), single("dips")))
            runner.advance() // a pull-ups set logged: on the rest

            runner.moveUp(MoveUpTarget.Member("1"))

            assertEquals(
                listOf("Pull-ups done null", "Dips now null", "Pull-ups next Member(memberKey=0)"),
                runner.targets(),
            )
            runner.moveUp(MoveUpTarget.Member("0"))
            assertEquals(
                listOf("rest", "Pull-ups 2", "rest", "Pull-ups 3", "Dips 1", "Dips 2", "Dips 3"),
                runner.ahead(),
            )
        }

        /** Back after a move leaves the exercise on screen split in two; its later half is still the one on screen. */
        @Test
        fun `the rest of the exercise on screen can't be tapped, even where a move left it further down`() {
            val runner = Runner(workoutOf(single("pullups"), single("dips")))
            runner.advance() // a pull-ups set logged: on the rest
            runner.moveUp(MoveUpTarget.Member("1"))
            runner.prev() // takes the set back: pull-ups set 1 on screen, its last two sets behind the dips
            val before = runner.state

            assertEquals(
                listOf("Pull-ups now null", "Dips next Member(memberKey=1)", "Pull-ups next null"),
                runner.targets(),
            )
            runner.moveUp(MoveUpTarget.Member("0"))
            assertSame(before, runner.state)
        }

        @Test
        fun `nothing can be tapped once a session is parked`() {
            val runner = Runner(null)
            runner.send(RunnerCommand.AddExercise(runner.exercise("dips")))
            repeat(3) { runner.advance() }

            assertEquals(listOf("Dips done null"), runner.targets())
        }
    }
}
