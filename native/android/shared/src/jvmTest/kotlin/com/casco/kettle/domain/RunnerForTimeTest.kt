package com.casco.kettle.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

/**
 * A for time's step (#649, #653): the clock runs until the last round is counted and then holds, Done
 * logs the time it held, taking a round back resumes it, the cap ends the run unfinished, and the load
 * opens where an AMRAP's does (#672).
 */
class RunnerForTimeTest {
    private val exercises =
        RUNNER_EXERCISES +
            Exercise("fran", "Fran", ExerciseConfig.ForTime(rounds = 3, timeCapSec = 600.0, targetWeightKg = 40.0)) +
            Exercise("ladder", "Ladder", ExerciseConfig.ForTime(rounds = 5))

    private fun runner(
        vararg ids: String,
        context: RunnerContext = RunnerContext(),
    ) = Runner(workoutOf(*ids.map(::single).toTypedArray()), exercises, context = context)

    @Nested
    inner class Finishing {
        @Test
        fun `the last round holds the clock, and Done logs the time it held`() {
            val runner = runner("fran", "pullups")
            runner.tick(30)
            runner.rounds(1)
            runner.tick(30)
            runner.rounds(2)
            runner.tick(35)
            runner.rounds(3)
            runner.tick(40)

            assertEquals(0, runner.index)
            assertEquals(95L, runner.inputs.finishedAtSec)
            runner.advance()
            assertEquals(SessionEntry.ForTime("fran", true, 3, 95.0, 40.0), runner.entry<SessionEntry.ForTime>("fran"))
        }

        @Test
        fun `taking the last round back resumes the clock, counting the time since`() {
            val runner = runner("fran")
            runner.tick(90)
            runner.rounds(3)
            runner.tick(10)
            runner.rounds(2)
            assertNull(runner.inputs.finishedAtSec)
            runner.tick(20)
            runner.rounds(3)
            runner.advance()

            assertEquals(120.0, runner.entry<SessionEntry.ForTime>("fran")?.elapsedSec)
        }

        /** The card's Undo (#655): "Round 2 done" from a held 3-round finish takes the finish back. */
        @Test
        fun `the card's round before the last takes back a held finish, as the screen's Undo does`() {
            val runner = runner("fran")
            runner.tick(90)
            runner.rounds(3)
            runner.tick(10)
            runner.send(RunnerCommand.RoundDone(2, runner.snapshot.visit))

            assertEquals(2L, runner.inputs.roundsCompleted)
            assertNull(runner.inputs.finishedAtSec)
        }

        @Test
        fun `the card's last round holds the clock, and a repeat of it changes nothing`() {
            val runner = runner("fran")
            runner.rounds(2)
            runner.tick(90)
            runner.send(RunnerCommand.RoundDone(3, runner.snapshot.visit))
            runner.tick(5)
            runner.send(RunnerCommand.RoundDone(3, runner.snapshot.visit))

            assertEquals(90L, runner.inputs.finishedAtSec)
        }

        @Test
        fun `a held clock is not ended by the cap running out`() {
            val runner = runner("fran", "pullups")
            runner.tick(590)
            runner.rounds(3)
            runner.tick(30)
            runner.away(600)

            assertEquals(0, runner.index)
            runner.advance()
            assertEquals(590.0, runner.entry<SessionEntry.ForTime>("fran")?.elapsedSec)
        }

        /**
         * Undone past the cap (#681 review): the run ends at the cap as it would have, and the step after
         * starts now, not back at the cap, which logged a rest nobody took and backdated what followed.
         */
        @Test
        fun `a finish taken back after the cap has passed ends the run now, not at the cap`() {
            val runner = runner("fran", "rest", "pullups")
            runner.tick(540)
            runner.rounds(3)
            runner.away(180)
            runner.rounds(2)
            runner.tick(1)

            assertEquals(1, runner.index)
            assertEquals(
                SessionEntry.ForTime("fran", false, 2, 600.0, 40.0),
                runner.entry<SessionEntry.ForTime>("fran"),
            )
        }

        @Test
        fun `rounds stop at the target`() {
            val runner = runner("fran")
            runner.rounds(5)

            assertEquals(3L, runner.inputs.roundsCompleted)
        }
    }

    @Nested
    inner class Unfinished {
        @Test
        fun `the cap ends the run unfinished, with its rounds and extra reps`() {
            val runner = runner("fran", "pullups")
            runner.rounds(2)
            runner.extraReps(14)
            runner.tick(600)

            assertEquals(1, runner.index)
            assertEquals(
                SessionEntry.ForTime("fran", false, 2, 600.0, 40.0, 14),
                runner.entry<SessionEntry.ForTime>("fran"),
            )
        }

        @Test
        fun `Done before the last round logs an unfinished run at the time so far`() {
            val runner = runner("fran", "pullups")
            runner.tick(200)
            runner.rounds(1)
            runner.advance()

            assertEquals(
                SessionEntry.ForTime("fran", false, 1, 200.0, 40.0),
                runner.entry<SessionEntry.ForTime>("fran"),
            )
        }

        @Test
        fun `an unfinished run with no work is not logged`() {
            val runner = runner("fran", "pullups")
            runner.weight(0.0)
            runner.tick(30)
            runner.advance()

            assertTrue(runner.entries.none { it is SessionEntry.ForTime })
        }

        @Test
        fun `an uncapped run counts up and never ends by itself`() {
            val runner = runner("ladder", "pullups")
            runner.tick(30)
            runner.away(5000)

            assertEquals(0, runner.index)
            assertEquals(5030L, runner.elapsed())
        }

        @Test
        fun `paused time is left out of the time logged`() {
            val runner = runner("fran")
            runner.tick(60)
            runner.send(RunnerCommand.TogglePause)
            runner.away(300)
            runner.send(RunnerCommand.TogglePause)
            runner.tick(40)
            runner.rounds(3)
            runner.advance()

            assertEquals(100.0, runner.entry<SessionEntry.ForTime>("fran")?.elapsedSec)
        }
    }

    @Nested
    inner class Load {
        @Test
        fun `opens on the heavier of last time's load and the target`() {
            val prior = finishedSession("p", SessionEntry.ForTime("fran", true, 3, 500.0, weightKg = 50.0))

            assertEquals(50.0, runner("fran", context = RunnerContext(listOf(prior))).inputs.weightKg)
            assertEquals(40.0, runner("fran").inputs.weightKg)
        }

        @Test
        fun `a loaded AMRAP opens on last time's load and logs the load it was done at`() {
            val loaded = exercises + Exercise("thrusters", "Thrusters", ExerciseConfig.Amrap(300.0, 30.0))
            val prior = finishedSession("p", SessionEntry.Amrap("thrusters", 6, null, weightKg = 35.0))
            val runner =
                Runner(workoutOf(single("thrusters")), loaded, context = RunnerContext(listOf(prior)))
            assertEquals(35.0, runner.inputs.weightKg)
            runner.rounds(5)
            runner.advance()

            assertEquals(SessionEntry.Amrap("thrusters", 5, null, 35.0), runner.entry<SessionEntry.Amrap>("thrusters"))
        }

        @Test
        fun `an unloaded AMRAP logs no load`() {
            val runner = runner("grinder")
            runner.rounds(4)
            runner.advance()

            assertNull(runner.entry<SessionEntry.Amrap>("grinder")?.weightKg)
        }
    }

    @Test
    fun `a held clock survives the state file`() {
        val runner = runner("fran")
        runner.tick(90)
        runner.rounds(3)
        val snapshot = runner.snapshot
        val read = (decodeRunnerSnapshot(encodeRunnerSnapshot(snapshot)) as SnapshotRead.Read).snapshot

        assertEquals(snapshot, read)
        assertEquals(90L, read.inputs.finishedAtSec)
    }

    /** A session open across the upgrade (#681 review): 0.20.0's state file has none of the new keys. */
    @Test
    fun `a state file written before for time still reads`() {
        val runner = runner("grinder")
        runner.rounds(2)
        val snapshot = runner.snapshot
        val old = withoutKeys(encodeRunnerSnapshot(snapshot), setOf("finishedAtSec", "targetRounds", "targetWeightKg"))
        val read = decodeRunnerSnapshot(old)

        assertTrue(read is SnapshotRead.Read, "$read")
        assertEquals(snapshot, (read as SnapshotRead.Read).snapshot)
    }

    private fun withoutKeys(
        json: String,
        keys: Set<String>,
    ): String {
        fun strip(element: JsonElement): JsonElement =
            when (element) {
                is JsonObject -> JsonObject(element.filterKeys { it !in keys }.mapValues { strip(it.value) })
                is JsonArray -> JsonArray(element.map(::strip))
                else -> element
            }
        val stripped = strip(Json.parseToJsonElement(json))
        assertTrue(stripped.toString().length < json.length, "nothing was stripped")
        return stripped.toString()
    }
}
