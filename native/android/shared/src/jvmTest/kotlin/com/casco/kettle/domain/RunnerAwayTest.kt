package com.casco.kettle.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** A session left alone where nothing runs it on (#777): what is scheduled as it is left, and how it ends. */
class RunnerAwayTest {
    private fun runner(vararg ids: String) = Runner(workoutOf(*ids.map(::single).toTypedArray()))

    /** On the first set's 90-second rest, ten seconds in. */
    private fun resting() =
        runner("pullups").apply {
            advance()
            now += 10 * MS
        }

    private fun Runner.schedule(limitMs: Long = LIMIT) = awaySchedule(state, leftAt = now, limitMs)

    @Test
    fun `each step that ends by itself is ahead, with what it hands over to`() {
        val schedule = runner("plank", "pullups").schedule(limitMs = 0)

        assertEquals(upcomingStepEnds(runner("plank", "pullups").snapshot), schedule.ends.map { it.at })
        assertTrue(schedule.ends.first().ended is RunnerStep.Hold)
        val last = schedule.ends.last()
        assertEquals("pullups", (last.next as RunnerStep.Reps).exerciseId)
        assertEquals(last.next, last.after.step)
        assertNull(schedule.idleEndsAt)
    }

    @Test
    fun `the last step of all hands over to nothing, and leaves nothing to forget`() {
        val schedule = runner("burpees").schedule()
        assertNull(schedule.ends.last().next)
        assertNull(schedule.idleEndsAt)
    }

    @Test
    fun `the limit runs from leaving on a set, and from the rest's end on a rest`() {
        val waiting = runner("pullups").apply { now += 10 * MS }
        assertEquals(waiting.now + LIMIT, waiting.schedule().idleEndsAt)

        val resting = resting()
        assertEquals(T0 + 90 * MS + LIMIT, resting.schedule().idleEndsAt)
        // A long rest's end, not the moment of leaving, is the last thing that happened.
        assertEquals(
            resting
                .schedule()
                .ends
                .single()
                .at + LIMIT,
            resting.schedule().idleEndsAt,
        )
    }

    @Test
    fun `off never ends one`() {
        val runner = resting()
        assertNull(runner.schedule(limitMs = 0).idleEndsAt)
        assertNull(endedWhileAway(runner.state, runner.now, limitMs = 0, now = runner.now + 1_000 * LIMIT))
    }

    @Test
    fun `ends exactly when the schedule said it would`() {
        val runner = resting()
        val due = checkNotNull(runner.schedule().idleEndsAt)
        assertNull(endedWhileAway(runner.state, runner.now, LIMIT, due - 1))
        assertNotNull(endedWhileAway(runner.state, runner.now, LIMIT, due))
    }

    @Test
    fun `saves the rest that ran out, ended at it, with nothing for the set it left`() {
        val runner = resting()
        val ended = checkNotNull(endedWhileAway(runner.state, runner.now, LIMIT, runner.now + 10 * LIMIT))

        val session = ended.state.session
        assertEquals(isoInstant(T0 + 90 * MS), session.endedAt)
        val sets = (session.entries.single() as SessionEntry.Reps).sets
        assertEquals(listOf(90.0), sets.map { it.restTakenSec })
        assertEquals(
            listOf(RunnerEffect.WriteSession(session), RunnerEffect.Completed(session, idle = true)),
            ended.effects,
        )
    }

    @Test
    fun `a workout that ran out by itself isn't a forgotten one`() {
        val runner = runner("burpees")
        assertNull(endedWhileAway(runner.state, runner.now, LIMIT, runner.now + 10 * LIMIT))
    }

    private companion object {
        const val LIMIT = 15 * 60 * MS
    }
}
