package com.casco.kettle.shell.widget

import com.casco.kettle.domain.Library
import com.casco.kettle.domain.NextUp
import com.casco.kettle.domain.ParseResult
import com.casco.kettle.domain.ProgramPlaces
import com.casco.kettle.domain.Session
import com.casco.kettle.domain.SessionLog
import com.casco.kettle.domain.SessionParams
import com.casco.kettle.domain.parseLibraryYaml
import com.casco.kettle.shell.files.FakeStoredFiles
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.time.Instant

private val NewYork = TimeZone.of("America/New_York")

/** What the widget says of the files (#703). Which slot is next is `:shared`'s `ProgramPlacesTest`. */
@RunWith(RobolectricTestRunner::class)
class WidgetStateTest {
    private class Files(
        var library: Library?,
        var sessions: List<Session> = emptyList(),
    ) : FakeStoredFiles() {
        override fun library() = library

        override fun sessionLog() = SessionLog(sessions, emptyList())
    }

    private val now = Instant.parse("2026-07-24T12:00:00Z")

    private fun stateOf(
        files: Files,
        at: Instant = now,
    ) = widgetState(files, at, NewYork)

    private fun ran(
        week: Long,
        day: String,
        startedAt: String,
    ) = Session(1, "s$week$day", "push", "plan", week, day, startedAt, null, emptyList())

    @Test
    fun `a program's next slot, with its week, day and equipment`() {
        val state = stateOf(Files(library(PROGRAM)))

        assertEquals(
            WidgetState.Queued(
                "Push",
                1,
                "Monday",
                listOf("Kettlebell", "My mat"),
                SessionParams.ProgramSlot("plan", 1, "Monday"),
            ),
            state,
        )
    }

    @Test
    @Config(qualifiers = "pt")
    fun `known equipment in the reader's language, the user's own as written`() {
        val state = stateOf(Files(library(PROGRAM, equipment = "jump_rope, My mat"))) as WidgetState.Queued

        assertEquals(listOf("Corda de pular", "My mat"), state.equipment)
    }

    // The card's own answer, not one like it.
    @Test
    fun `the same slot Today names, before and after a session`() {
        val library = library(PROGRAM)
        for (sessions in listOf(emptyList(), listOf(ran(1, "Monday", "2026-07-20T12:00:00Z")))) {
            val card = ProgramPlaces(library, sessions, now, NewYork).nextUp as NextUp.Queued
            val widget = stateOf(Files(library, sessions)) as WidgetState.Queued
            assertEquals(card.sessionParams, widget.start)
            assertEquals(card.workout.name, widget.workout)
        }
    }

    @Test
    fun `a workout of the day has no week`() {
        val state = stateOf(Files(library("programs: []"))) as WidgetState.Queued

        assertEquals(null, state.weekNumber)
        assertEquals(SessionParams.Workout("push"), state.start)
    }

    // 02:00 UTC on the 26th is still the 25th in New York: only the local day spends a rest slot.
    @Test
    fun `a rest slot clears at the phone's midnight, not UTC's`() {
        val files = Files(library(PROGRAM), listOf(ran(1, "Monday", "2026-07-24T12:00:00Z")))

        assertEquals(WidgetState.Rest(1, "Tuesday"), stateOf(files, Instant.parse("2026-07-26T02:00:00Z")))
        val cleared = stateOf(files, Instant.parse("2026-07-26T04:00:00Z")) as WidgetState.Queued
        assertEquals("Wednesday", cleared.weekDay)
    }

    @Test
    fun `no workouts`() {
        assertEquals(
            WidgetState.NoWorkouts,
            stateOf(Files(Library(1, emptyList(), emptyList(), emptyList()))),
        )
    }

    @Test
    fun `an unreadable library is never the last one read`() {
        val files = Files(library(PROGRAM))
        stateOf(files)
        files.library = null

        assertEquals(WidgetState.Unreadable, stateOf(files))
    }

    @Test
    fun `a read that throws is unreadable, not the launcher's to catch`() {
        val throwing =
            object : FakeStoredFiles() {
                override fun library(): Library = error("no")
            }

        assertEquals(WidgetState.Unreadable, widgetState(throwing, now, NewYork))
    }

    @Test
    fun `the day turns at whichever midnight is first`() {
        fun turn(
            at: String,
            zone: String,
        ) = nextDayTurn(Instant.parse(at), TimeZone.of(zone)).toString()

        // New York's is 04:00 UTC in summer.
        assertEquals("2026-07-25T00:00:00Z", turn("2026-07-24T12:00:00Z", "America/New_York"))
        assertEquals("2026-07-25T04:00:00Z", turn("2026-07-25T00:00:00Z", "America/New_York"))
        assertEquals("2026-07-24T15:00:00Z", turn("2026-07-24T12:00:00Z", "Asia/Tokyo"))
        assertEquals("2026-07-25T00:00:00Z", turn("2026-07-24T12:00:00Z", "UTC"))
        // Clocks go back: the 1st of November is 25 hours long.
        assertEquals("2026-11-02T05:00:00Z", turn("2026-11-02T00:00:00Z", "America/New_York"))
    }
}

internal fun library(
    programs: String,
    equipment: String = "kettlebell, My mat",
): Library = (parseLibraryYaml(LIBRARY.replace("EQUIPMENT", equipment) + programs) as ParseResult.Ok).value

private val LIBRARY =
    """
    version: 1
    exercises:
      - id: swing
        name: Swing
        type: reps
        equipment: [EQUIPMENT]
        config:
          sets: 3
          target_reps_min: 10
          rest_sec: 60
    workouts:
      - id: push
        name: Push
        blocks:
          - type: exercise
            exercise: swing

    """.trimIndent()

internal val PROGRAM =
    """
    programs:
      - id: plan
        name: Plan
        weeks:
          - week: 1
            day: Monday
            workout: push
          - week: 1
            day: Tuesday
            rest_day: true
          - week: 1
            day: Wednesday
            workout: push
    """.trimIndent()
