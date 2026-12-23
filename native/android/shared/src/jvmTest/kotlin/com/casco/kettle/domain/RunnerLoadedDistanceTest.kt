package com.casco.kettle.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

/**
 * A loaded-distance set (#675): it counts up from the moment it opens, Done logs the time and the load
 * on screen, the load carries to the next set and can change on the rest screen, and End leaves a set in
 * progress out of the log.
 */
class RunnerLoadedDistanceTest {
    private val exercises =
        RUNNER_EXERCISES +
            Exercise(
                "sled",
                "Sled push",
                ExerciseConfig.LoadedDistance(50.0, sets = 3, restSec = 90.0, targetWeightKg = 140.0),
            ) +
            Exercise("carry", "Carry", ExerciseConfig.LoadedDistance(20.0, sets = 2, restSec = 0.0))

    private fun runner(
        vararg ids: String,
        context: RunnerContext = RunnerContext(),
    ) = Runner(workoutOf(*ids.map(::single).toTypedArray()), exercises, context = context)

    @Nested
    inner class TheSet {
        @Test
        fun `counts up from the moment it opens and Done logs the time and the load`() {
            val runner = runner("sled")
            runner.tick(41)
            assertEquals(41L, runner.elapsed())
            runner.advance()

            val logged = runner.entry<SessionEntry.LoadedDistance>("sled")
            assertEquals(
                SessionEntry.LoadedDistance("sled", 50.0, listOf(LoadedDistanceSetLog(41.0, 140.0, 0.0))),
                logged,
            )
        }

        @Test
        fun `never ends by itself`() {
            val runner = runner("sled")
            runner.tick(3600)

            assertEquals(0, runner.index)
            assertTrue(runner.step is RunnerStep.LoadedDistance)
        }

        @Test
        fun `logs the load on screen, and no load as none`() {
            val runner = runner("sled")
            runner.weight(152.0)
            runner.tick(44)
            runner.advance()
            runner.advance()
            runner.weight(0.0)
            runner.tick(30)
            runner.advance()

            val sets = runner.entry<SessionEntry.LoadedDistance>("sled")?.sets.orEmpty()
            assertEquals(listOf(152.0, null), sets.map { it.weightKg })
        }

        @Test
        fun `paused time is left out of the time logged`() {
            val runner = runner("sled")
            runner.tick(20)
            runner.send(RunnerCommand.TogglePause)
            runner.away(300)
            runner.send(RunnerCommand.TogglePause)
            runner.tick(15)
            runner.advance()

            assertEquals(
                35.0,
                runner
                    .entry<SessionEntry.LoadedDistance>("sled")
                    ?.sets
                    ?.single()
                    ?.durationSec,
            )
        }

        @Test
        fun `a set at 0 s is not written`() {
            val runner = runner("sled", "pullups")
            runner.advance()

            assertNull(runner.snapshot.entryIndex["0"])
        }

        @Test
        fun `the rest after a set writes the time taken onto it`() {
            val runner = runner("sled")
            runner.tick(40)
            runner.advance()
            runner.tick(60)
            runner.advance()

            assertEquals(
                60.0,
                runner
                    .entry<SessionEntry.LoadedDistance>("sled")
                    ?.sets
                    ?.single()
                    ?.restTakenSec,
            )
        }
    }

    @Nested
    inner class Load {
        @Test
        fun `opens on the target, then the heavier of last time's best set and the target`() {
            val prior =
                finishedSession(
                    "p",
                    SessionEntry.LoadedDistance("sled", 50.0, listOf(LoadedDistanceSetLog(40.0, 160.0, 0.0))),
                )

            assertEquals(140.0, runner("sled").inputs.weightKg)
            assertEquals(160.0, runner("sled", context = RunnerContext(listOf(prior))).inputs.weightKg)
        }

        @Test
        fun `carries to the next set, and the rest screen changes it`() {
            val runner = runner("sled")
            runner.weight(150.0)
            runner.tick(40)
            runner.advance()
            assertEquals(150.0, runner.inputs.weightKg)
            runner.weight(160.0)
            runner.tick(90)

            assertTrue(runner.step is RunnerStep.LoadedDistance)
            assertEquals(160.0, runner.inputs.weightKg)
        }

        @Test
        fun `a set back to back carries the last set's load`() {
            val runner = runner("carry")
            runner.weight(24.0)
            runner.tick(20)
            runner.advance()

            assertEquals(24.0, runner.inputs.weightKg)
        }

        @Test
        fun `a set carried at no load stays at no load rather than reaching for the target`() {
            val runner = runner("sled")
            runner.weight(0.0)
            runner.tick(40)
            runner.advance()
            runner.tick(90)

            assertEquals(0.0, runner.inputs.weightKg)
        }
    }

    @Nested
    inner class WaysOut {
        @Test
        fun `End mid-set leaves the set out and keeps the finished ones`() {
            val runner = runner("sled")
            runner.tick(40)
            runner.advance()
            runner.advance()
            runner.tick(20)
            runner.finish()

            assertEquals(1, runner.entry<SessionEntry.LoadedDistance>("sled")?.sets?.size)
            assertEquals(1, runner.completions)
        }

        @Test
        fun `in a circuit, each round's visit is one set, seeded from today's last, and End mid-visit leaves it out`() {
            val runner = Runner(workoutOf(circuitOf("sled", "carry")), exercises, context = RunnerContext())
            runner.weight(150.0)
            runner.tick(40)
            runner.advance()
            runner.tick(20)
            runner.advance()

            assertTrue(runner.step is RunnerStep.LoadedDistance)
            assertEquals(150.0, runner.snapshot.inputs.weightKg)
            runner.tick(10)
            runner.finish()

            assertEquals(listOf(40.0), runner.entry<SessionEntry.LoadedDistance>("sled")?.sets?.map { it.durationSec })
        }

        @Test
        fun `End in the first set writes no entry`() {
            val runner = runner("sled")
            runner.tick(30)
            runner.finish()

            assertTrue(runner.entries.none { it is SessionEntry.LoadedDistance })
        }

        @Test
        fun `Back straight after Done takes the set back`() {
            val runner = runner("sled")
            runner.tick(40)
            runner.advance()
            runner.tick(30)
            runner.advance()
            runner.tick(45)
            runner.advance()
            runner.prev()

            assertEquals(1, runner.entry<SessionEntry.LoadedDistance>("sled")?.sets?.size)
        }
    }

    @Nested
    inner class Records {
        private val prior =
            finishedSession(
                "p",
                SessionEntry.LoadedDistance("sled", 50.0, listOf(LoadedDistanceSetLog(40.0, 140.0, 0.0))),
            )

        @Test
        fun `marks while the time is under last best's at its load, and goes out after`() {
            val runner = runner("sled", context = RunnerContext(listOf(prior)))
            runner.tick(39)
            assertTrue(beatsPersonalBest(runner.state, listOf(prior), runner.now))
            runner.tick(1)
            assertFalse(beatsPersonalBest(runner.state, listOf(prior), runner.now))
        }

        @Test
        fun `a heavier load marks whatever the time`() {
            val runner = runner("sled", context = RunnerContext(listOf(prior)))
            runner.weight(145.0)
            runner.tick(90)

            assertTrue(beatsPersonalBest(runner.state, listOf(prior), runner.now))
        }

        @Test
        fun `last time is the newest session's best set`() {
            val runner = runner("sled", context = RunnerContext(listOf(prior)))

            assertEquals(PreviousSet.LoadedDistance(140.0, 40.0, 50.0), previousSet(runner.snapshot, listOf(prior)))
        }
    }

    @Test
    fun `a set in progress survives the state file`() {
        val runner = runner("sled")
        runner.weight(150.0)
        runner.tick(20)
        val snapshot = runner.snapshot
        val read = (decodeRunnerSnapshot(encodeRunnerSnapshot(snapshot)) as SnapshotRead.Read).snapshot

        assertEquals(snapshot, read)
    }
}
