package com.casco.kettle.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** The rep half of double progression (#714): which set aims for one more rep, and when there's none to aim for. */
class RepProgressionTest {
    /** Set [setIndex] of three planned, 8 to 12 reps. */
    private fun squat(setIndex: Long) = RunnerStep.Reps(0, "k", "squat", "Squat", 8, 12, null, setIndex, 3, null)

    /** A finished session that logged [reps] of squats, one set each, at [kg] (null for bodyweight). */
    private fun session(
        vararg reps: Long,
        kg: Double? = null,
        id: String = "last",
    ) = finishedSession(id, SessionEntry.Reps("squat", reps.map { RepsSetLog(it, kg, restTakenSec = 90.0) }))

    /** What each of the three sets gets from [prior]. */
    private fun bySet(vararg prior: Session) = (1L..3L).map { repProgression(squat(it), prior.toList()) }

    @Test
    fun `the weakest set aims for one more, and the rest for nothing new`() {
        assertEquals(listOf(null, RepProgression.Aim(5), null), bySet(session(8, 4, 6)))
    }

    @Test
    fun `a tie goes to the later set, the one fatigue holds down`() {
        assertEquals(listOf(null, null, RepProgression.Aim(7)), bySet(session(8, 6, 6)))
    }

    @Test
    fun `every set at the top leaves a weighted exercise to Try, and readies a bodyweight one`() {
        assertEquals(listOf(null, null, null), bySet(session(12, 12, 12, kg = 20.0)))
        val ready = RepProgression.ReadyToProgress
        assertEquals(listOf(ready, ready, ready), bySet(session(12, 12, 12)))
    }

    @Test
    fun `the aim stops at the step's own top, however narrow`() {
        // A step capped at 8, as a program week's override resolves it: last session's 10s are at its
        // top, and a 7 aims for 8, not past it.
        val week = { setIndex: Long -> squat(setIndex).copy(targetReps = 5, targetRepsMax = 8) }
        assertEquals(RepProgression.ReadyToProgress, repProgression(week(1), listOf(session(10, 10, 10))))
        assertEquals(RepProgression.Aim(8), repProgression(week(3), listOf(session(10, 9, 7))))
    }

    @Test
    fun `a session that logged fewer sets than planned aims for nothing`() {
        assertEquals(listOf(null, null, null), bySet(session(8, 4)))
    }

    @Test
    fun `counts last session against the planned sets, not today's edited count`() {
        val prior = listOf(session(8, 4, 6))
        // A set added today (setTotal 4) keeps the aim; dropping to 2 doesn't let a short session in.
        assertEquals(RepProgression.Aim(5), repProgression(squat(2).copy(setTotal = 4), prior, plannedSets = 3))
        assertEquals(null, repProgression(squat(2).copy(setTotal = 2), listOf(session(8, 4)), plannedSets = 3))
    }

    @Test
    fun `a weighted exercise below the top aims too`() {
        assertEquals(listOf(null, RepProgression.Aim(10), null), bySet(session(12, 9, 11, kg = 20.0)))
    }

    @Test
    fun `aims for nothing with no range, no history, or only unfinished history`() {
        val prior = listOf(session(8, 4, 6))
        assertEquals(null, repProgression(squat(2).copy(targetRepsMax = null), prior))
        assertEquals(null, repProgression(squat(2), emptyList()))
        assertEquals(null, repProgression(squat(2), listOf(session(8, 4, 6).copy(endedAt = null))))
    }

    @Test
    fun `reads the newest finished session, not an older one`() {
        // Newest first: last session's 9, 10, 10 decides, not the 8, 4, 6 before it.
        val prior = listOf(session(9, 10, 10, id = "new"), session(8, 4, 6, id = "old"))
        assertEquals(listOf(RepProgression.Aim(10), null, null), bySet(*prior.toTypedArray()))
    }

    @Test
    fun `a circuit member aims for nothing, keeping its last round`() {
        val member = squat(2).copy(circuit = CircuitPosition(round = 1, rounds = 3, member = 0, memberTotal = 2))
        assertEquals(null, repProgression(member, listOf(session(8, 4, 6))))
        assertEquals(null, repProgression(member, listOf(session(12, 12, 12))))
    }

    @Test
    fun `only the planned sets count, not one added last session past them`() {
        // Last session added a fourth set, the weakest; today has three, so set 2 still climbs.
        assertEquals(listOf(null, RepProgression.Aim(10), null), bySet(session(10, 9, 10, 6)))
        val ready = RepProgression.ReadyToProgress
        assertEquals(listOf(ready, ready, ready), bySet(session(12, 12, 12, 6)))
    }
}
