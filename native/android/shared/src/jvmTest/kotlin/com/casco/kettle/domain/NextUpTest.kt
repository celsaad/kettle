package com.casco.kettle.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import kotlin.time.Instant

/**
 * `nextWeekAfter`, from RN Home, which went (#235): the literal next slot. What Today's card makes of it,
 * rest days and all, is `ProgramPlacesTest`'s.
 */
class NextUpTest {
    private fun session(
        program: String?,
        week: Long?,
        day: String? = null,
        startedAt: Instant = Instant.parse("2026-07-01T09:00:00Z"),
    ) = Session(1, startedAt.toString(), "w", program, week, day, startedAt.toString(), null, emptyList())

    @Nested
    inner class NextWeekAfter {
        private val program =
            Program("prog", "Prog", (1L..3L).map { ProgramWeek.Training(it, workoutId = "full") })

        @Test
        fun `starts at the first week when there is no prior session`() {
            assertEquals(1L, nextWeekAfter(program, emptyList()).week)
        }

        @Test
        fun `picks the next week after the most recent tracked session`() {
            assertEquals(2L, nextWeekAfter(program, listOf(session("prog", 1))).week)
        }

        @Test
        fun `wraps back to the first week after the last one`() {
            assertEquals(1L, nextWeekAfter(program, listOf(session("prog", 3))).week)
        }

        @Test
        fun `falls back to the first week when the referenced week no longer exists in the program`() {
            assertEquals(1L, nextWeekAfter(program, listOf(session("prog", 99))).week)
        }

        // Week 3 deleted while on it (#456): carry on into what follows, not over from Week 1.
        @Test
        fun `carries on from a deleted week rather than starting over`() {
            val deleted =
                Program("prog", "Prog", listOf(1L, 2L, 4L).map { ProgramWeek.Training(it, workoutId = "full") })

            assertEquals(4L, nextWeekAfter(deleted, listOf(session("prog", 3))).week)
        }

        // A day gone after the two before it were logged: on after the last of them still standing (#456).
        @Test
        fun `carries on after the newest session whose slot still stands`() {
            val days =
                Program(
                    "prog",
                    "Prog",
                    listOf(
                        ProgramWeek.Training(2, "A", "full"),
                        ProgramWeek.Training(2, "B", "full"),
                        ProgramWeek.Training(3, "A", "full"),
                    ),
                )
            val logged = listOf("C", "B", "A").map { session("prog", 2, it) }

            val next = nextWeekAfter(days, logged)
            assertEquals(3L to "A", next.week to next.day)
        }

        // Nothing logged still standing: that week again from its first slot, the nearest place left.
        @Test
        fun `carries on in the same week when only the day logged is gone`() {
            val days =
                Program(
                    "prog",
                    "Prog",
                    listOf(
                        ProgramWeek.Training(1, "A", "full"),
                        ProgramWeek.Training(2, "A", "full"),
                        ProgramWeek.Training(2, "B", "full"),
                        ProgramWeek.Training(3, "A", "full"),
                    ),
                )

            val next = nextWeekAfter(days, listOf(session("prog", 2, "C")))
            assertEquals(2L to "A", next.week to next.day)
        }

        @Test
        fun `ignores a session belonging to a different program`() {
            assertEquals(1L, nextWeekAfter(program, listOf(session("other-prog", 2))).week)
        }

        // The literal next slot: whether a rest slot is still owed is ProgramPlaces', which has a clock.
        @Test
        fun `returns a rest slot as the literal next one, without skipping it`() {
            val withRest =
                Program(
                    "prog",
                    "Prog",
                    listOf(ProgramWeek.Training(1, "Day 1", "full"), ProgramWeek.RestDay(1, "Day 2")),
                )

            assertTrue(nextWeekAfter(withRest, listOf(session("prog", 1, "Day 1"))) is ProgramWeek.RestDay)
        }
    }

    /**
     * The days of one week number run in the order they were written: `day` is free user text. These
     * pin RN's fix of a `localeCompare` tiebreak that ran a calendar week Friday → Monday → Saturday.
     */
    @Nested
    inner class TheOrderTheDaysOfAWeekRunIn {
        private fun weekOf(days: List<String>) =
            Program("prog", "Prog", days.map { ProgramWeek.Training(1, it, "full") })

        private fun after(
            program: Program,
            day: String,
        ) = nextWeekAfter(program, listOf(session("prog", 1, day))).day

        private val weekdays = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

        @Test
        fun `opens a calendar week on Monday rather than on whichever day sorts first`() {
            assertEquals("Monday", nextWeekAfter(weekOf(weekdays), emptyList()).day)
        }

        @Test
        fun `advances a calendar week one weekday at a time`() {
            val program = weekOf(weekdays)

            assertEquals("Tuesday", after(program, "Monday"))
            assertEquals("Sunday", after(program, "Saturday"))
        }

        // Numbered labels, the seed's old workaround, still broke past nine as text.
        @Test
        fun `counts numbered days numerically past nine`() {
            val program = weekOf((1..10).map { "Day $it" })

            assertEquals("Day 2", after(program, "Day 1"))
            assertEquals("Day 10", after(program, "Day 9"))
        }

        // Pins the mechanism: a sort that stopped keeping equal elements in input order fails here.
        @Test
        fun `preserves file order for labels with no order of their own`() {
            val program = weekOf(listOf("C", "A", "B"))

            assertEquals("C", nextWeekAfter(program, emptyList()).day)
            assertEquals("A", after(program, "C"))
        }

        @Test
        fun `still orders by week number first, whatever the days are called`() {
            val program =
                Program(
                    "prog",
                    "Prog",
                    listOf(ProgramWeek.Training(2, "Monday", "full"), ProgramWeek.Training(1, "Tuesday", "full")),
                )

            assertEquals(1L, nextWeekAfter(program, emptyList()).week)
        }
    }
}
