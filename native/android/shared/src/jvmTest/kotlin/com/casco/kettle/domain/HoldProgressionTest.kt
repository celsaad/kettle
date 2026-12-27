package com.casco.kettle.domain

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** A hold ready for the next rung of its ladder (#732): every planned set held to the top of its target. */
class HoldProgressionTest {
    /** Set 1 of three planned, a 20–40s range, which ends by itself at 40s. */
    private val range = RunnerStep.Hold(0, "k", "plank", "Plank", 20.0, 40.0, 40.0, 1, 3, null)

    /** A fixed 30s target: it ends by itself at 30s, which is its top. */
    private val fixed = range.copy(holdTargetSec = 30.0, holdTargetMaxSec = null, holdEndSec = 30.0)

    /** No target: counts up until Done, with no top to reach. */
    private val maxEffort = range.copy(holdTargetSec = null, holdTargetMaxSec = null, holdEndSec = null)

    /** A finished session that logged [holds] of planks, one set each. */
    private fun session(
        vararg holds: Double,
        id: String = "last",
    ) = finishedSession(id, SessionEntry.TimedHold("plank", holds.map { TimedHoldSetLog(it, restTakenSec = 60.0) }))

    private fun ready(
        step: RunnerStep.Hold,
        vararg prior: Session,
        plannedSets: Long = step.setTotal,
    ) = holdReadyToProgress(step, prior.toList(), plannedSets)

    @Test
    fun `a range is ready once every set held to its max, not its min`() {
        assertTrue(ready(range, session(40.0, 40.0, 40.0)))
        assertFalse(ready(range, session(40.0, 25.0, 40.0)))
    }

    @Test
    fun `a fixed target is its own top, since the hold can't run past it`() {
        assertTrue(ready(fixed, session(30.0, 30.0, 30.0)))
        assertFalse(ready(fixed, session(30.0, 30.0, 21.0)))
    }

    @Test
    fun `half a second short still reaches the top, and more than that is an early drop`() {
        assertTrue(ready(fixed, session(30.0, 29.5, 30.0)))
        assertFalse(ready(fixed, session(30.0, 29.4, 30.0)))
    }

    @Test
    fun `a max-effort hold has no top to reach`() {
        assertFalse(ready(maxEffort, session(90.0, 90.0, 90.0)))
    }

    @Test
    fun `a session that logged fewer sets than planned isn't ready`() {
        assertFalse(ready(fixed, session(30.0, 30.0)))
    }

    @Test
    fun `counts last session against the planned sets, not today's edited count`() {
        // A set dropped today (setTotal 2) doesn't let a two-set session in; one added (4) doesn't ask for four.
        assertFalse(ready(fixed.copy(setTotal = 2), session(30.0, 30.0), plannedSets = 3))
        assertTrue(ready(fixed.copy(setTotal = 4), session(30.0, 30.0, 30.0), plannedSets = 3))
    }

    @Test
    fun `no planned sets readies nothing, rather than every one of none being at the top`() {
        assertFalse(ready(fixed, session(30.0, 30.0, 30.0), plannedSets = 0))
    }

    @Test
    fun `only the planned sets count, not one added last session past them`() {
        assertTrue(ready(fixed, session(30.0, 30.0, 30.0, 12.0)))
    }

    @Test
    fun `not ready with no history, only unfinished history, or a circuit`() {
        assertFalse(ready(fixed))
        assertFalse(ready(fixed, session(30.0, 30.0, 30.0).copy(endedAt = null)))
        val member = fixed.copy(circuit = CircuitPosition(round = 1, rounds = 3, member = 0, memberTotal = 2))
        assertFalse(ready(member, session(30.0, 30.0, 30.0)))
    }

    @Test
    fun `reads the newest finished session, not an older one`() {
        assertFalse(ready(fixed, session(30.0, 20.0, 30.0, id = "new"), session(30.0, 30.0, 30.0, id = "old")))
        assertTrue(ready(fixed, session(30.0, 30.0, 30.0, id = "new"), session(30.0, 20.0, 30.0, id = "old")))
    }

    @Test
    fun `last session as Last time reads it, so reps there after a type change leave nothing to go on`() {
        val asReps =
            finishedSession("new", SessionEntry.Reps("plank", List(3) { RepsSetLog(10, null, restTakenSec = 60.0) }))
        assertFalse(ready(fixed, asReps, session(30.0, 30.0, 30.0, id = "old")))
    }

    @Test
    fun `another exercise's holds in the same session don't count`() {
        val other = finishedSession("last", SessionEntry.TimedHold("hang", List(3) { TimedHoldSetLog(30.0, 0.0) }))
        assertFalse(ready(fixed, other))
    }
}
