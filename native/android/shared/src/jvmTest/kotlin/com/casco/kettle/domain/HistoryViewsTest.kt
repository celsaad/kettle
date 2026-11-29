package com.casco.kettle.domain

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

/**
 * `historySessionsView`'s cases from RN's History tests, which went with RN History
 * (#202). RN's asserted the finished labels; here the selector returns their numbers, and the words
 * are History's screen test's (`HistoryScreenTest`, in `pt`). The rest pin what RN's view did without
 * a case of its own: rest entries dropped, a session of rounds, the editable flag and the day in the reader's zone.
 */
class HistoryViewsTest {
    private val library =
        Library(
            1,
            listOf(Exercise("lsit", "L-Sit", ExerciseConfig.TimedHold(sets = 3, holdSecMin = 15.0, restSec = 60.0))),
            listOf(Workout("push-day", "Push day", emptyList())),
            emptyList(),
        )

    private fun session(
        vararg entries: SessionEntry,
        workout: String? = "push-day",
        startedAt: String = "2026-07-24T09:00:00.000Z",
        endedAt: String? = "2026-07-24T09:12:00.000Z",
    ) = Session(1, startedAt, workout, null, null, null, startedAt, endedAt, entries.toList())

    private fun rows(
        sessions: List<Session>,
        of: Library = library,
        zone: TimeZone = TimeZone.UTC,
    ) = historySessionsView(
        sessions,
        of,
        zone,
        ProgramPlaces(of, sessions, Instant.parse("2026-07-24T12:00:00Z"), zone),
    )

    private fun view(session: Session) = rows(listOf(session)).single()

    private fun hold(vararg secs: Double) = SessionEntry.TimedHold("lsit", secs.map { TimedHoldSetLog(it, 0.0) })

    @Test
    fun `counts the sets and minutes a row shows`() {
        val single = view(session(hold(20.0)))
        assertEquals(1, single.sets)
        assertEquals(12, single.minutes)

        assertEquals(2, view(session(hold(20.0, 18.0))).sets)
    }

    @Test
    fun `names a session after its workout, or nothing when it was started ad-hoc`() {
        assertEquals("Push day", view(session()).workoutName)
        assertNull(view(session(workout = null)).workoutName)
    }

    // A workout deleted from the library since is still the user's own words for it.
    @Test
    fun `falls back to the workout's id once it is gone from the library`() {
        assertEquals("pull-day", view(session(workout = "pull-day")).workoutName)
    }

    @Test
    fun `lists each entry by exercise name with what it put up, leaving rests out`() {
        val row =
            view(
                session(
                    hold(20.0, 18.5),
                    SessionEntry.Rest("rest", 60.0),
                    SessionEntry.Reps("gone", listOf(RepsSetLog(reps = 8, restTakenSec = 0.0))),
                ),
            )

        assertEquals(
            listOf(
                HistoryEntryView("L-Sit", EntryResult.Holds(listOf(20.0, 18.5)), 0),
                HistoryEntryView("gone", EntryResult.Reps(listOf(8L), listOf(null)), 2),
            ),
            row.entries,
        )
    }

    @Test
    fun `counts in rounds only a session of intervals alone`() {
        val emom = SessionEntry.Emom("swings", List(10) { EmomMinuteLog() })
        assertTrue(view(session(emom, SessionEntry.Rest("rest", 60.0), SessionEntry.Amrap("grind", 4))).inRounds)
        assertFalse(view(session(emom, hold(20.0))).inRounds)
        assertFalse(view(session(emom, SessionEntry.Cardio("row", durationSec = 600.0))).inRounds)
        // Nothing logged but rests is no rounds, and its count of 0 reads as sets.
        assertFalse(view(session(SessionEntry.Rest("rest", 60.0))).inRounds)
    }

    // The runner owns a running session's file and writes through its own copy, so an edit would be lost.
    @Test
    fun `offers editing only once a session has finished`() {
        assertTrue(view(session()).editable)
        assertFalse(view(session(endedAt = null)).editable)
    }

    @Test
    fun `dates a session by the day it started where the reader is`() {
        val late = session(startedAt = "2026-07-24T23:30:00.000Z")

        assertEquals(LocalDate(2026, 7, 24), view(late).day)
        assertEquals(
            LocalDate(2026, 7, 25),
            rows(listOf(late), zone = TimeZone.of("Asia/Tokyo")).single().day,
        )
    }

    @Test
    fun `reduces every entry type to what it put up`() {
        assertEquals(EntryResult.Rounds(5, null), sessionEntryResult(SessionEntry.Hiit("b", 5)))
        assertEquals(EntryResult.Rounds(7, 3), sessionEntryResult(SessionEntry.Amrap("g", 7, extraReps = 3)))
        assertEquals(
            EntryResult.Intervals(3, 20),
            sessionEntryResult(SessionEntry.Emom("s", listOf(EmomMinuteLog(10), EmomMinuteLog(10), EmomMinuteLog()))),
        )
        // No reps entered at all is no total, not a total of 0.
        assertEquals(
            EntryResult.Intervals(2, null),
            sessionEntryResult(SessionEntry.Emom("s", List(2) { EmomMinuteLog() })),
        )
        assertEquals(
            EntryResult.Cardio(600.0, null),
            sessionEntryResult(SessionEntry.Cardio("row", durationSec = 600.0)),
        )
        assertEquals(EntryResult.Rest(90.0), sessionEntryResult(SessionEntry.Rest("rest", 90.0)))
    }

    /** Sessions' weeks (#414): newest first as listed, each on the reader's own first weekday. */
    @Test
    fun `groups rows by the week they started in, on the calendar's first weekday`() {
        // Sunday 26 July and Saturday 25 July: two weeks counted from Sunday, one from Monday.
        val rows =
            rows(
                listOf(
                    session(hold(20.0), startedAt = "2026-07-26T09:00:00.000Z"),
                    session(hold(20.0), startedAt = "2026-07-25T09:00:00.000Z"),
                ),
            )

        assertEquals(
            listOf(LocalDate(2026, 7, 26) to 1, LocalDate(2026, 7, 19) to 1),
            historyWeeks(rows, DayOfWeek.SUNDAY).map { it.start to it.rows.size },
        )
        assertEquals(
            listOf(LocalDate(2026, 7, 20) to 2),
            historyWeeks(rows, DayOfWeek.MONDAY).map { it.start to it.rows.size },
        )
    }

    /** "not a date" sorts above ISO text in the log, but its group still comes after every dated week. */
    @Test
    fun `puts rows with no day in one week of their own, after the dated ones`() {
        val rows =
            rows(
                listOf(session(hold(20.0), startedAt = "not a date"), session(hold(20.0))),
            )

        assertEquals(listOf(LocalDate(2026, 7, 20), null), historyWeeks(rows, DayOfWeek.MONDAY).map { it.start })
    }

    /**
     * Offsets that differ can bring a row out of week order in the text-sorted log; the weeks still run
     * newest first.
     */
    @Test
    fun `orders weeks newest first, whatever order their rows came in`() {
        val rows =
            rows(
                listOf(
                    session(hold(20.0), startedAt = "2026-07-14T09:00:00.000Z"),
                    session(hold(20.0), startedAt = "2026-07-24T09:00:00.000Z"),
                ),
            )

        assertEquals(
            listOf(LocalDate(2026, 7, 20), LocalDate(2026, 7, 13)),
            historyWeeks(rows, DayOfWeek.MONDAY).map { it.start },
        )
    }

    // Start again (#281): what ran, at its current version, and said so when it's gone.

    private val program =
        Program("base", "Base", listOf(ProgramWeek.Training(2, "Mon", workoutId = "push-day")))
    private val withProgram = library.copy(programs = listOf(program))

    private fun slot(
        week: Long,
        day: String?,
        id: String = "s",
    ) = Session(1, id, "push-day", "base", week, day, "2026-07-24T09:00:00.000Z", null, emptyList())

    @Test
    fun `starts a plain session's workout again`() {
        assertEquals(StartAgain.Start(SessionParams.Workout("push-day")), startAgain(session(), library, false))
    }

    @Test
    fun `starts the newest program session's slot again`() {
        val newest = slot(2, "Mon")
        assertEquals(
            StartAgain.Start(SessionParams.ProgramSlot("base", 2, "Mon")),
            startAgain(newest, withProgram, true),
        )
    }

    // The program's place is read from its newest session: an older slot would set it back, or switch
    // programs, from one tap on an old row. Its workout alone leaves the program where it is.
    @Test
    fun `starts an older program session's workout alone`() {
        assertEquals(
            StartAgain.Start(SessionParams.Workout("push-day")),
            startAgain(slot(2, "Mon"), withProgram, false),
        )
    }

    // #581, end to end: by Home's rules (#569) a hand-edited session with a program and no week still
    // picks the active program, so another program's older slot is an old row; but the place is read
    // from a session with a week, so the same program's older slot is still its place.
    @Test
    fun `reads the program's place as Home does around a session with no week`() {
        val withOther =
            withProgram.copy(
                programs =
                    withProgram.programs +
                        Program("other", "Other", listOf(ProgramWeek.Training(1, workoutId = "push-day"))),
            )
        val noWeek = slot(2, "Mon", id = "new").copy(programWeek = null)
        val elsewhere = noWeek.copy(program = "other")
        val older = slot(2, "Mon", id = "old")
        val other = rows(listOf(elsewhere, older), withOther)
        assertEquals(StartAgain.Start(SessionParams.Workout("push-day")), other.last().again)
        val same = rows(listOf(noWeek, older), withOther)
        assertEquals(StartAgain.Start(SessionParams.ProgramSlot("base", 2, "Mon")), same.last().again)
    }

    @Test
    fun `falls back to the workout when the slot is gone, or runs something else`() {
        val gone = slot(3, "Mon")
        assertEquals(StartAgain.Start(SessionParams.Workout("push-day")), startAgain(gone, withProgram, true))
        val pull = Workout("pull-day", "Pull day", emptyList())
        val repointed =
            library.copy(
                workouts = library.workouts + pull,
                programs =
                    listOf(
                        Program("base", "Base", listOf(ProgramWeek.Training(2, "Mon", workoutId = "pull-day"))),
                    ),
            )
        val newest = slot(2, "Mon")
        assertEquals(StartAgain.Start(SessionParams.Workout("push-day")), startAgain(newest, repointed, true))
    }

    // A slot whose workout was deleted resolved to nothing, and opened an empty runner.
    @Test
    fun `says a workout deleted since is gone, a program's included, and offers nothing for an ad-hoc one`() {
        assertEquals(StartAgain.Gone, startAgain(session(workout = "deleted"), library, false))
        val newest = slot(2, "Mon")
        assertEquals(StartAgain.Gone, startAgain(newest, withProgram.copy(workouts = emptyList()), true))
        assertNull(startAgain(session(workout = null), library, false))
        assertEquals(StartAgain.Gone, view(session(workout = "deleted")).again)
    }
}
