package com.casco.kettle.domain

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import kotlin.time.Instant

/**
 * A program's place in the log, read once (#611): Today's card (`nextUp`, from RN Home, which went,
 * #235), where a program stands (`today`, `position`), and the session its place is read from
 * (`isPlace`), which History's Start again follows. The dates are built in New York, so the
 * calendar-day arithmetic runs in a real zone on every machine.
 */
class ProgramPlacesTest {
    private val zone = TimeZone.of("America/New_York")

    private fun session(
        program: String?,
        week: Long?,
        day: String? = null,
        startedAt: Instant = Instant.parse("2026-07-01T09:00:00Z"),
        id: String = startedAt.toString(),
    ) = Session(1, id, "push-day", program, week, day, startedAt.toString(), null, emptyList())

    private fun nextUp(
        library: Library,
        sessions: List<Session>,
        now: Instant,
        zone: TimeZone,
    ) = ProgramPlaces(library, sessions, now, zone).nextUp

    /**
     * How a rest day clears itself off Home. Nothing about one is logged, so elapsed calendar days move
     * it along: with `R` consecutive rest slots, `restsServed = max(0, daysSince(lastSession) - 1)`.
     */
    @Nested
    inner class RestDays {
        private val library =
            Library(
                1,
                emptyList(),
                listOf(Workout("push", "Push", emptyList()), Workout("pull", "Pull", emptyList())),
                listOf(
                    Program(
                        "prog",
                        "Prog",
                        listOf(
                            ProgramWeek.Training(1, "Day 1", "push"),
                            ProgramWeek.RestDay(1, "Day 2", "Walk."),
                            ProgramWeek.Training(1, "Day 3", "pull"),
                        ),
                    ),
                ),
            )

        private fun withWeeks(vararg weeks: ProgramWeek) =
            library.copy(programs = listOf(Program("prog", "Prog", weeks.toList())))

        /** July [day] 2026 at [hour] in [zone]. */
        private fun july(
            day: Int,
            hour: Int,
        ): Instant = LocalDateTime(2026, 7, day, hour, 0).toInstant(zone)

        private val monday = july(27, 18)

        /** 9:00 [days] calendar days after Monday, stepped by date. */
        private fun dayAfter(days: Int) =
            LocalDate(2026, 7, 27).plus(DatePeriod(days = days)).atTime(9, 0).toInstant(zone)

        private fun trainedOn(at: Instant) = listOf(session("prog", 1, "Day 1", at))

        private fun view(
            at: Instant,
            of: Library = library,
            sessions: List<Session> = trainedOn(monday),
        ) = ProgramPlaces(of, sessions, at, zone).nextUp

        @Test
        fun `shows the rest day on the evening of the session before it`() {
            val rest = view(monday) as NextUp.Rest

            assertEquals("Day 2", rest.weekDay)
            assertEquals("Walk.", rest.weekNotes)
        }

        @Test
        fun `still shows it the next day, which is the day being rested`() {
            assertTrue(view(dayAfter(1)) is NextUp.Rest)
        }

        @Test
        fun `moves on to the next workout the day after that`() {
            val queued = view(dayAfter(2)) as NextUp.Queued

            assertEquals("pull", queued.workout.id)
            assertEquals("Day 3", queued.weekDay)
        }

        @Test
        fun `stays moved on after a long layoff rather than re-owing the rest day`() {
            assertTrue(view(dayAfter(30)) is NextUp.Queued)
        }

        @Test
        fun `offers the next workout as an escape hatch while resting`() {
            assertEquals(SessionParams.ProgramSlot("prog", 1, "Day 3"), (view(monday) as NextUp.Rest).skipTo)
        }

        // The rest card names where train anyway goes, by the workout's own name (#412).
        @Test
        fun `names the workout the escape hatch starts`() {
            assertEquals("Pull", (view(monday) as NextUp.Rest).skipToWorkout)
        }

        @Test
        fun `names no workout for an escape hatch whose workout is gone`() {
            val gone = library.copy(workouts = library.workouts.filter { it.id != "pull" })

            val rest = view(monday, gone) as NextUp.Rest

            assertEquals(SessionParams.ProgramSlot("prog", 1, "Day 3"), rest.skipTo)
            assertNull(rest.skipToWorkout)
        }

        // Today's strip outlines the slot the card shows: the rest slot itself, not the one after it.
        @Test
        fun `points at the rest slot shown, then at the workout once it is spent`() {
            val program = library.programs.single()

            assertEquals(ProgramPosition(program, 1), view(monday)?.position)
            assertEquals(ProgramPosition(program, 2), view(dayAfter(2))?.position)
        }

        @Test
        fun `points at the second of two rest slots on the second day`() {
            val twoRests =
                withWeeks(
                    ProgramWeek.Training(1, "Day 1", "push"),
                    ProgramWeek.RestDay(1, "Day 2"),
                    ProgramWeek.RestDay(1, "Day 3"),
                    ProgramWeek.Training(1, "Day 4", "pull"),
                )

            assertEquals(2, view(dayAfter(2), twoRests)?.position?.index)
        }

        @Test
        fun `spends two consecutive rest slots over two days`() {
            val twoRests =
                withWeeks(
                    ProgramWeek.Training(1, "Day 1", "push"),
                    ProgramWeek.RestDay(1, "Day 2"),
                    ProgramWeek.RestDay(1, "Day 3"),
                    ProgramWeek.Training(1, "Day 4", "pull"),
                )

            assertEquals("Day 2", (view(dayAfter(1), twoRests) as NextUp.Rest).weekDay)
            assertEquals("Day 3", (view(dayAfter(2), twoRests) as NextUp.Rest).weekDay)
            assertTrue(view(dayAfter(3), twoRests) is NextUp.Queued)
        }

        // No session tracked against the program means no anchor to count days from, so it shows the
        // rest day rather than guessing, and "train anyway" is the way out.
        @Test
        fun `shows a leading rest day when the program has never been run`() {
            val leadingRest = withWeeks(ProgramWeek.RestDay(1, "Day 1"), ProgramWeek.Training(1, "Day 2", "push"))

            val rest = view(monday, leadingRest, emptyList()) as NextUp.Rest

            assertEquals("Day 1", rest.weekDay)
            assertEquals(SessionParams.ProgramSlot("prog", 1, "Day 2"), rest.skipTo)
        }

        // The schema refuses it on import, but the in-app editor can build it, and a link to nowhere is
        // worse than no link.
        @Test
        fun `leaves the escape hatch empty when nothing in the program runs anything`() {
            val allRest = withWeeks(ProgramWeek.RestDay(1))

            assertNull((view(monday, allRest, emptyList()) as NextUp.Rest).skipTo)
        }

        @Test
        fun `wraps a trailing rest day round to the next cycle`() {
            val trailingRest = withWeeks(ProgramWeek.Training(1, "Day 1", "push"), ProgramWeek.RestDay(1, "Day 2"))

            assertTrue(view(dayAfter(1), trailingRest) is NextUp.Rest)
            // Finishing a program restarts it.
            assertEquals("Day 1", (view(dayAfter(2), trailingRest) as NextUp.Queued).weekDay)
        }

        // The rest closing the last week names the first week's session, the one the wrap reaches.
        @Test
        fun `names the next cycle's first session from a rest closing the last week`() {
            val twoWeeks =
                withWeeks(
                    ProgramWeek.Training(1, "Day 1", "push"),
                    ProgramWeek.Training(2, "Day 1", "pull"),
                    ProgramWeek.RestDay(2, "Day 2"),
                )

            val rest = view(monday, twoWeeks, listOf(session("prog", 2, "Day 1", monday))) as NextUp.Rest

            assertEquals(SessionParams.ProgramSlot("prog", 1, "Day 1"), rest.skipTo)
            assertEquals("Push", rest.skipToWorkout)
        }

        // A day boundary in local time, not 24 hours: 23:00 to 01:00 the next morning is a day gone by.
        @Test
        fun `counts calendar days in the reader's zone rather than elapsed hours`() {
            val lateSession = listOf(session("prog", 1, "Day 1", july(27, 23)))

            assertTrue(view(july(29, 1), sessions = lateSession) is NextUp.Queued)
        }
    }

    @Nested
    inner class WithoutAProgram {
        private val push = Workout("push", "Push", emptyList())
        private val pull = Workout("pull", "Pull", emptyList())

        @Test
        fun `queues nothing for a library with no workouts`() {
            assertNull(
                nextUp(Library(1, emptyList(), emptyList(), emptyList()), emptyList(), Instant.DISTANT_PAST, zone),
            )
        }

        // The pick rotates by UTC day, so it holds still through a day rather than flickering.
        @Test
        fun `picks a library workout by the day, with a bare workout id to start`() {
            val library = Library(1, emptyList(), listOf(push, pull), emptyList())
            val day = Instant.fromEpochMilliseconds(20_000L * 86_400_000)

            val today = nextUp(library, emptyList(), day, zone) as NextUp.Queued
            val tomorrow = nextUp(library, emptyList(), Instant.fromEpochMilliseconds(20_001L * 86_400_000), zone)

            assertEquals(push, today.workout)
            assertNull(today.weekNumber)
            // No program put it there, so Today draws no program row or strip.
            assertNull(today.position)
            assertEquals(SessionParams.Workout("push"), today.sessionParams)
            assertEquals(pull, (tomorrow as NextUp.Queued).workout)
        }

        @Test
        fun `falls back to a library workout when the program's slot names one that is gone`() {
            val library =
                Library(
                    1,
                    emptyList(),
                    listOf(push),
                    listOf(Program("p", "P", listOf(ProgramWeek.Training(1, workoutId = "gone")))),
                )

            val queued = nextUp(library, emptyList(), Instant.DISTANT_PAST, zone) as NextUp.Queued

            assertEquals(SessionParams.Workout("push"), queued.sessionParams)
            assertNull(queued.position)
        }

        // The program the newest program session ran under, not the library's first.
        @Test
        fun `follows the program the latest session ran under`() {
            val library =
                Library(
                    1,
                    emptyList(),
                    listOf(push, pull),
                    listOf(
                        Program("a", "A", listOf(ProgramWeek.Training(1, workoutId = "push"))),
                        Program("b", "B", listOf(ProgramWeek.Training(1, workoutId = "pull", notes = "Easy."))),
                    ),
                )

            val queued = nextUp(library, listOf(session("b", 1)), Instant.DISTANT_PAST, zone) as NextUp.Queued

            assertEquals(pull, queued.workout)
            assertEquals(1L, queued.weekNumber)
            assertEquals("Easy.", queued.weekNotes)
            assertEquals(SessionParams.ProgramSlot("b", 1, null), queued.sessionParams)
        }
    }

    /** Where a program stands, for Program detail's grid and Library's rows (#437, #413). */
    @Nested
    inner class Position {
        private val base =
            Program(
                "base",
                "Base",
                listOf(
                    ProgramWeek.Training(1, "Mon", "a"),
                    ProgramWeek.RestDay(1, "Tue"),
                    ProgramWeek.Training(2, "Mon", "a"),
                    ProgramWeek.Training(1, "Wed", "b"),
                ),
            )
        private val other = Program("other", "Other", listOf(ProgramWeek.Training(1, workoutId = "a")))
        private val library =
            Library(
                1,
                emptyList(),
                listOf(Workout("a", "A", emptyList()), Workout("b", "B", emptyList())),
                listOf(other, base),
            )
        private val monday = LocalDateTime(2026, 7, 27, 18, 0).toInstant(zone)

        private fun places(
            sessions: List<Session>,
            now: Instant = monday,
        ) = ProgramPlaces(library, sessions, now, zone)

        @Test
        fun `stands at the slot after the newest session run under it, for a program Today doesn't run`() {
            val places = places(listOf(session("other", 1, startedAt = monday), session("base", 1, "Mon")))

            assertEquals(other, places.today?.program)
            assertEquals(ProgramPosition(base, 1), places.position(base))
        }

        @Test
        fun `stands at the start with nothing run, active or not`() {
            assertEquals(0, places(emptyList()).position(base)?.index)
            assertEquals(0, places(emptyList()).position(other)?.index)
            assertNull(places(emptyList()).position(base.copy(weeks = emptyList())))
        }

        // The active program reads Today's own position, so Program detail and Today never name different
        // next slots: here the rest day after Monday is spent, which the slot after the newest session isn't.
        @Test
        fun `is Today's own for the active program, past a rest day already served`() {
            val wednesday = LocalDateTime(2026, 7, 29, 9, 0).toInstant(zone)
            val places = places(listOf(session("base", 1, "Mon", startedAt = monday)), wednesday)

            assertEquals(ProgramPosition(base, 2), places.today)
            assertEquals(places.today, places.position(base))
        }
    }

    /** The session the active program's place is read from, which Start again alone may run as its slot. */
    @Nested
    inner class Place {
        private val program =
            Program(
                "base",
                "Base",
                listOf(ProgramWeek.Training(1, "A", "push"), ProgramWeek.Training(1, "B", "push")),
            )
        private val library =
            Library(
                1,
                emptyList(),
                listOf(Workout("push", "Push", emptyList())),
                listOf(program, Program("other", "Other", listOf(ProgramWeek.Training(1, workoutId = "push")))),
            )

        private fun places(vararg sessions: Session) =
            ProgramPlaces(library, sessions.toList(), Instant.parse("2026-07-01T09:00:00Z"), zone)

        @Test
        fun `is the active program's newest session`() {
            val newest = session("base", 1, "B", id = "new")
            val older = session("base", 1, "A", id = "old")

            val places = places(newest, older)

            assertTrue(places.isPlace(newest))
            assertFalse(places.isPlace(older))
        }

        // By Home's rules (#569): a hand-edited session with a program and no week still picks the active
        // program, so an older slot of a program it no longer runs is an old row; but the place is read
        // from a session with a week, so the same program's older slot is still its place.
        @Test
        fun `is read as Home reads it around a session with no week`() {
            val noWeek = session("base", null, id = "new")
            val older = session("base", 1, "A", id = "old")

            assertFalse(places(noWeek.copy(program = "other"), older).isPlace(older))
            assertTrue(places(noWeek, older).isPlace(older))
            assertFalse(places(noWeek, older).isPlace(noWeek))
        }

        // #461: a Save that removes a slot unplaces its sessions, which keep `program`. They still say which
        // program is active, but its place is the older session still placed, which Today carries on after.
        @Test
        fun `passes over an unplaced session to the one still placed`() {
            val unplaced = session("base", null, null, id = "unplaced")
            val placed = session("base", 1, "A", id = "placed")
            val places = places(unplaced, placed)

            assertFalse(places.isPlace(unplaced))
            assertTrue(places.isPlace(placed))
            assertEquals(ProgramPosition(program, 1), places.today)
        }

        // #456: a day removed by a hand edit or an import, not the editor, keeps its pair. Today carries on
        // after the newest session whose slot still stands, and the place is that session.
        @Test
        fun `is the newest session whose slot still stands`() {
            val lost = session("base", 1, "C", id = "lost")
            val standing = session("base", 1, "B", id = "standing")
            val places = places(lost, standing)

            assertFalse(places.isPlace(lost))
            assertTrue(places.isPlace(standing))
            assertEquals(ProgramPosition(program, 0), places.today)
        }

        @Test
        fun `falls to the library's first program when the newest session's program is gone`() {
            val deleted = session("deleted", 1, id = "deleted")
            val placed = session("base", 1, "A", id = "placed")
            val places = places(deleted, placed)

            assertFalse(places.isPlace(deleted))
            assertTrue(places.isPlace(placed))
            assertEquals(ProgramPosition(program, 1), places.today)
        }

        @Test
        fun `is no session at all with nothing standing`() {
            val lost = session("base", 2, "A", id = "lost")

            assertFalse(places(lost).isPlace(lost))
        }

        // The rest-day anchor is the newest session with any week, standing or not, and stays apart from
        // the place: a lost day trained this evening still owes the rest after the place's slot.
        @Test
        fun `leaves the rest-day anchor on the newest session with a week`() {
            val withRest =
                library.copy(
                    programs =
                        listOf(
                            Program(
                                "base",
                                "Base",
                                listOf(
                                    ProgramWeek.Training(1, "A", "push"),
                                    ProgramWeek.RestDay(1, "B"),
                                    ProgramWeek.Training(1, "D", "push"),
                                ),
                            ),
                        ),
                )
            val monday = LocalDateTime(2026, 7, 27, 18, 0).toInstant(zone)
            val lost = session("base", 1, "C", startedAt = monday, id = "lost")
            val place = session("base", 1, "A", startedAt = Instant.parse("2026-07-20T09:00:00Z"), id = "place")
            val places = ProgramPlaces(withRest, listOf(lost, place), monday, zone)

            assertTrue(places.isPlace(place))
            assertEquals("B", (places.nextUp as NextUp.Rest).weekDay)
        }
    }

    /**
     * History's Start again runs a slot on the row Today reads the place from, and on no other (#611). The
     * two read it in two copies before, which disagreed in the first two cases here.
     */
    @Nested
    inner class StartAgainAgreesWithToday {
        private fun library(vararg slots: ProgramWeek) =
            Library(
                1,
                emptyList(),
                listOf(Workout("push-day", "Push day", emptyList())),
                listOf(Program("base", "Base", slots.toList())),
            )

        private fun again(
            library: Library,
            sessions: List<Session>,
        ): List<StartAgain?> {
            val places = ProgramPlaces(library, sessions, Instant.parse("2026-07-01T09:00:00Z"), zone)
            return historySessionsView(sessions, library, zone, places).map { it.again }
        }

        // The newest program session's program is deleted: Today falls to the library's first program,
        // and so does Start again, which used to keep the deleted id and start the bare workout.
        @Test
        fun `follows the library's first program past a deleted one`() {
            val library = library(ProgramWeek.Training(2, "Mon", "push-day"))
            val sessions =
                listOf(
                    session("deleted", 1, id = "new"),
                    session("base", 2, "Mon", id = "old"),
                )

            assertEquals(StartAgain.Start(SessionParams.ProgramSlot("base", 2, "Mon")), again(library, sessions).last())
        }

        // The newest session's day was removed by a hand edit: Today reads the place from the row before
        // it, and Start again runs that row's slot, which used to start only its bare workout.
        @Test
        fun `runs the slot of the newest session whose slot still stands`() {
            val library = library(ProgramWeek.Training(1, "A", "push-day"), ProgramWeek.Training(1, "B", "push-day"))
            val sessions =
                listOf(
                    session("base", 1, "C", id = "lost"),
                    session("base", 1, "B", id = "standing"),
                )

            assertEquals(
                listOf(
                    StartAgain.Start(SessionParams.Workout("push-day")),
                    StartAgain.Start(SessionParams.ProgramSlot("base", 1, "B")),
                ),
                again(library, sessions),
            )
        }

        // Narrowed on purpose: a week-2 session logged with no day, once the user hand-adds day names, no
        // longer stands, so Today starts week 2 again from its first entry (#456) and Start again runs
        // the bare workout, where it used to run week 2's first entry under the program.
        @Test
        fun `starts the bare workout for a session whose week has since been given day names`() {
            val library = library(ProgramWeek.Training(2, "A", "push-day"), ProgramWeek.Training(2, "B", "push-day"))
            val sessions = listOf(session("base", 2, null, id = "unnamed"))

            assertEquals(listOf(StartAgain.Start(SessionParams.Workout("push-day"))), again(library, sessions))
            val places = ProgramPlaces(library, sessions, Instant.parse("2026-07-01T09:00:00Z"), zone)
            assertEquals(ProgramPosition(library.programs.single(), 0), places.today)
        }

        // #461's unplaced session, one whose slot a Save removed, starts its workout alone.
        @Test
        fun `starts an unplaced session's workout alone`() {
            val library = library(ProgramWeek.Training(1, "A", "push-day"))
            val sessions =
                listOf(
                    session("base", null, null, id = "unplaced"),
                    session("base", 1, "A", id = "placed"),
                )

            assertEquals(
                listOf(
                    StartAgain.Start(SessionParams.Workout("push-day")),
                    StartAgain.Start(SessionParams.ProgramSlot("base", 1, "A")),
                ),
                again(library, sessions),
            )
        }
    }
}
