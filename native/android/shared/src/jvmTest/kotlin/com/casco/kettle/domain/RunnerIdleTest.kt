package com.casco.kettle.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

/**
 * A forgotten session ending by itself (#723): which steps wait on the user, when the idle clock runs
 * out, and what [RunnerCommand.EndIdle] saves.
 */
class RunnerIdleTest {
    private val exercises =
        RUNNER_EXERCISES +
            Exercise("fran", "Fran", ExerciseConfig.ForTime(rounds = 3, timeCapSec = 600.0)) +
            Exercise("sled", "Sled push", ExerciseConfig.LoadedDistance(50.0, sets = 2, restSec = 90.0))

    private fun runner(vararg ids: String) = Runner(workoutOf(*ids.map(::single).toTypedArray()), exercises)

    /** The deadline for [runner] hidden at [hidden] with the 30-minute limit. */
    private fun deadline(
        runner: Runner,
        hidden: Long = runner.now,
    ) = idleEndAt(runner.snapshot, hiddenSince = hidden, limitMs = idleLimitMsOf(30))

    private fun paused(runner: Runner) = runner.also { it.send(RunnerCommand.TogglePause) }

    @Nested
    inner class WaitingOnTheUser {
        @Test
        fun `a reps set waits on the user, running or paused`() {
            assertNotNull(deadline(runner("pullups")))
            assertNotNull(deadline(paused(runner("pullups"))))
        }

        @Test
        fun `a parked ad-hoc session waits on the user`() {
            val runner = Runner(null, exercises)
            assertNull(runner.step)
            assertNotNull(deadline(runner))
        }

        @Test
        fun `a rest counts only paused`() {
            val runner = runner("pullups")
            runner.advance()
            assertTrue(runner.step is RunnerStep.Rest)
            assertNull(deadline(runner))
            assertNotNull(deadline(paused(runner)))
        }

        @Test
        fun `a hold with an end counts only paused`() {
            assertNull(deadline(runner("plank")))
            assertNotNull(deadline(paused(runner("plank"))))
        }

        @Test
        fun `a max hold counts only paused`() {
            val runner = runner("deadhang")
            assertNull((runner.step as RunnerStep.Hold).holdEndSec)
            assertNull(deadline(runner))
            assertNotNull(deadline(paused(runner)))
        }

        @Test
        fun `a countdown interval counts only paused`() {
            assertNull(deadline(runner("burpees")))
            assertNull(deadline(runner("grinder")))
            assertNull(deadline(runner("swings")))
            assertNotNull(deadline(paused(runner("burpees"))))
        }

        @Test
        fun `open-ended cardio counts only paused`() {
            assertNull(deadline(runner("walk")))
            assertNotNull(deadline(paused(runner("walk"))))
        }

        @Test
        fun `a for time counts only paused, even once it is finished and waiting for Done`() {
            val runner = runner("fran")
            assertNull(deadline(runner))
            runner.tick(30)
            runner.rounds(1)
            runner.rounds(2)
            runner.rounds(3)
            assertNotNull(runner.inputs.finishedAtSec)
            assertNull(deadline(runner))
            assertNotNull(deadline(paused(runner("fran"))))
        }

        @Test
        fun `a loaded-distance set counts only paused`() {
            assertNull(deadline(runner("sled")))
            assertNotNull(deadline(paused(runner("sled"))))
        }
    }

    @Nested
    inner class TheDeadline {
        @Test
        fun `runs from the later of the last activity and the moment the runner left the screen`() {
            val runner = runner("pullups")
            val active = runner.snapshot.updatedAt
            assertEquals(active + 30 * MINUTE, deadline(runner, hidden = active - 5 * MINUTE))
            assertEquals(active + 40 * MINUTE, deadline(runner, hidden = active + 10 * MINUTE))
        }

        @Test
        fun `moves with any activity`() {
            val runner = runner("pullups")
            val hidden = runner.now
            runner.now += 20 * MINUTE
            runner.reps(5)
            assertEquals(runner.now + 30 * MINUTE, deadline(runner, hidden))
        }

        @Test
        fun `is none while the runner is on screen, or with the setting Off`() {
            val runner = runner("pullups")
            assertNull(idleEndAt(runner.snapshot, hiddenSince = null, limitMs = idleLimitMsOf(30)))
            assertNull(idleEndAt(runner.snapshot, hiddenSince = runner.now, limitMs = 0))
        }
    }

    @Nested
    inner class EndIdle {
        @Test
        fun `ends at the last activity, keeping the sets logged and dropping the one on screen`() {
            val runner = runner("pullups")
            runner.reps(6)
            runner.advance()
            runner.advance()
            runner.reps(4)
            val active = runner.snapshot.updatedAt
            val hidden = runner.now
            runner.now += 31 * MINUTE

            runner.send(RunnerCommand.EndIdle(runner.snapshot.visit, hidden, idleLimitMsOf(30)))

            assertTrue(runner.state.finished)
            assertEquals(isoInstant(active), runner.written.endedAt)
            assertEquals(listOf(6L), runner.entry<SessionEntry.Reps>("pullups")?.sets?.map { it.reps })
            val completed = runner.effects.filterIsInstance<RunnerEffect.Completed>().single()
            assertTrue(completed.idle)
            assertEquals(runner.written, completed.session)
        }

        @Test
        fun `adopts no load picked on the set it drops`() {
            val runner = runner("pullups")
            runner.pick(25.0, 5)
            val hidden = runner.now
            runner.now += 31 * MINUTE

            runner.send(RunnerCommand.EndIdle(runner.snapshot.visit, hidden, idleLimitMsOf(30)))

            assertTrue(runner.state.finished)
            assertTrue(runner.adopted.isEmpty())
        }

        @Test
        fun `does nothing before the deadline`() {
            val runner = runner("pullups")
            val hidden = runner.now
            runner.now += 29 * MINUTE

            val transition = runner.send(RunnerCommand.EndIdle(runner.snapshot.visit, hidden, idleLimitMsOf(30)))

            assertFalse(runner.state.finished)
            assertTrue(transition.effects.isEmpty())
        }

        @Test
        fun `does nothing aimed at a step already left`() {
            val runner = runner("pullups")
            val hidden = runner.now
            val visit = runner.snapshot.visit
            runner.advance()
            runner.send(RunnerCommand.TogglePause)
            runner.now += 31 * MINUTE

            runner.send(RunnerCommand.EndIdle(visit, hidden, idleLimitMsOf(30)))

            assertFalse(runner.state.finished)
        }

        @Test
        fun `does nothing once the step is running a clock of its own again`() {
            val runner = runner("plank")
            runner.send(RunnerCommand.TogglePause)
            val hidden = runner.now
            runner.now += 31 * MINUTE
            runner.send(RunnerCommand.TogglePause)
            runner.now += 31 * MINUTE

            runner.send(RunnerCommand.EndIdle(runner.snapshot.visit, hidden, idleLimitMsOf(30)))

            assertFalse(runner.state.finished)
        }

        @Test
        fun `does nothing with the setting Off`() {
            val runner = runner("pullups")
            val hidden = runner.now
            runner.now += 120 * MINUTE

            runner.send(RunnerCommand.EndIdle(runner.snapshot.visit, hidden, 0))

            assertFalse(runner.state.finished)
        }

        @Test
        fun `a Finish is not an idle end`() {
            val runner = runner("pullups")
            runner.finish()
            assertFalse(
                runner.effects
                    .filterIsInstance<RunnerEffect.Completed>()
                    .single()
                    .idle,
            )
        }
    }

    @Test
    fun `a limit in seconds gives a deadline in seconds, and Settings' minutes convert`() {
        // session-check's debug-only short limit (#744): the deadline is the limit past the later of the
        // last activity and the hide, in ms, so 20 seconds is 20 seconds, not rounded to a minute.
        val reps = runner("pullups")
        val hidden = reps.snapshot.updatedAt + 1_000L
        assertEquals(hidden + 20_000L, idleEndAt(reps.snapshot, hiddenSince = hidden, limitMs = 20_000L))
        assertEquals(15 * 60_000L, idleLimitMsOf(15))
        assertEquals(0L, idleLimitMsOf(0))
        assertEquals(0L, idleLimitMsOf(-5))
    }
}

private const val MINUTE = 60_000L
