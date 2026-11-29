package com.casco.kettle.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

/**
 * A slot's identity (#461): the letters a repair and the editor label with, Import's clash, and the
 * moves the editor's Save carries the log along by. The rule itself and the repair's output are the
 * corpus's (`library.yaml`, `repair.yaml`); these are the pieces under them.
 */
class ProgramSlotsTest {
    private val program =
        Program(
            "p",
            "P",
            listOf(
                ProgramWeek.Training(1, null, "a"),
                ProgramWeek.Training(2, "A", "a"),
                ProgramWeek.Training(2, "B", "b"),
                ProgramWeek.Training(3, null, "c"),
            ),
        )

    private fun saved(draft: ProgramDraft) = (submitProgram(draft, program, emptyList()) as ProgramSubmit.Built).program

    private fun movesAfter(edit: (ProgramDraft) -> ProgramDraft): Map<Slot, Slot?> {
        val draft = edit(programDraftOf(program))
        return slotMoves(program, draft, saved(draft))
    }

    @Nested
    inner class Letters {
        @Test
        fun `count A to Z, then on as a spreadsheet's columns do`() {
            assertEquals(
                listOf("A", "B", "Z", "AA", "AB", "AZ", "BA"),
                listOf(0, 1, 25, 26, 27, 51, 52).map(::slotLetter),
            )
        }

        @Test
        fun `take the first one free`() {
            assertEquals("A", nextFreeLetter(emptySet()))
            assertEquals("C", nextFreeLetter(setOf("A", "B", "Day 3")))
        }
    }

    @Nested
    inner class Clash {
        private fun library(weeks: String) =
            """
            version: 1
            exercises: []
            workouts: [{ id: w, name: W, blocks: [] }]
            programs: [{ id: p, name: P, weeks: [$weeks] }]
            """.trimIndent()

        @Test
        fun `names the week of an unlabelled slot`() {
            assertEquals(
                SlotClash("p", 2, null),
                librarySlotClash(
                    library("{ week: 1, workout: w }, { week: 2, workout: w }, { week: 2, day: A, workout: w }"),
                ),
            )
        }

        @Test
        fun `names the week and the day a slot repeats`() {
            assertEquals(
                SlotClash("p", 1, "Mon"),
                librarySlotClash(library("{ week: 1, day: Mon, workout: w }, { week: 1, day: Mon, workout: w }")),
            )
        }

        @Test
        fun `is null where the file is refused for more than the rule, which the schema's list says whole`() {
            assertNull(librarySlotClash(library("""{ week: 1, workout: w }, { week: 1, workout: "" }""")))
        }

        @Test
        fun `is null for a library that keeps the rule, and for one that isn't YAML`() {
            assertNull(librarySlotClash(library("{ week: 1, workout: w }, { week: 2, workout: w }")))
            assertNull(librarySlotClash("programs: [unclosed"))
        }
    }

    @Nested
    inner class Moves {
        @Test
        fun `follow the weeks a delete renumbers, and unplace the deleted week's slot`() {
            assertEquals(
                mapOf(
                    Slot(1, null) to null,
                    Slot(2, "A") to Slot(1, "A"),
                    Slot(2, "B") to Slot(1, "B"),
                    Slot(3, null) to Slot(2, null),
                ),
                movesAfter { it.deletingWeek(1) },
            )
        }

        @Test
        fun `unplace a removed day even where another day takes its label`() {
            assertEquals(
                mapOf(Slot(2, "A") to null, Slot(2, "B") to Slot(2, "A")),
                movesAfter { draft -> draft.removingWeek(draft.weeks[1].key).let { it.withDay(it.weeks[1].key, "A") } },
            )
        }

        @Test
        fun `follow a renamed day, as Save trims it`() {
            assertEquals(mapOf(Slot(2, "B") to Slot(2, "Pull")), movesAfter { it.withDay(it.weeks[2].key, " Pull ") })
        }

        @Test
        fun `swap two weeks moved past each other`() {
            assertEquals(
                mapOf(Slot(2, "A") to Slot(3, "A"), Slot(2, "B") to Slot(3, "B"), Slot(3, null) to Slot(2, null)),
                movesAfter { it.movingWeek(3, -1) },
            )
        }

        @Test
        fun `follow the weeks a duplicate moves up, but give the copy none`() {
            assertEquals(mapOf(Slot(3, null) to Slot(4, null)), movesAfter { it.duplicatingWeek(2) })
        }

        @Test
        fun `follow a lone day labelled A as a second day is added`() {
            val workouts = listOf(Workout("a", "A", emptyList()))
            assertEquals(mapOf(Slot(1, null) to Slot(1, "A")), movesAfter { it.addingDay(1, "Day 2", workouts) })
        }

        @Test
        fun `are none for an edit that moves no slot`() {
            assertEquals(emptyMap<Slot, Slot?>(), movesAfter { it.movingDay(it.weeks[1].key, 1) })
            assertEquals(emptyMap<Slot, Slot?>(), movesAfter { it.withNotes(it.weeks[0].key, "Easy") })
        }
    }

    @Nested
    inner class Reslotting {
        private val moves = mapOf(Slot(2, "B") to Slot(1, "B"), Slot(3, null) to Slot(2, null))

        private fun session(
            program: String?,
            week: Long?,
            day: String?,
        ) = Session(1, "s", "a", program, week, day, "2026-11-01T10:00:00.000Z", null, emptyList())

        @Test
        fun `moves a session of the program logged against a slot that moved`() {
            val moved = session("p", 2, "B").reslotted("p", moves)
            assertEquals(1L, moved?.programWeek)
            assertEquals("B", moved?.programDay)
            assertEquals(2L, session("p", 3, null).reslotted("p", moves)?.programWeek)
        }

        @Test
        fun `leaves another program's session, an unmoved slot's and a plain workout's alone`() {
            assertNull(session("q", 2, "B").reslotted("p", moves))
            assertNull(session("p", 2, "A").reslotted("p", moves))
            assertNull(session("p", 3, "").reslotted("p", moves))
            assertNull(session(null, null, null).reslotted("p", moves))
        }

        @Test
        fun `unplaces a session of a slot that went, keeping its program`() {
            val unplaced = session("p", 2, "A").reslotted("p", mapOf(Slot(2, "A") to null))
            assertEquals("p", unplaced?.program)
            assertNull(unplaced?.programWeek)
            assertNull(unplaced?.programDay)
        }

        @Test
        fun `moves the runner's own session and writes it, past the snapshot's time`() {
            val runner = Runner(workoutOf(single("pullups")))
            runner.state = runner.state.copy(session = runner.state.session.copy(program = "p", programWeek = 3))
            val updatedAt = runner.snapshot.updatedAt
            runner.now += 5_000

            val moved = reslotRunner(runner.state, Reslot("p", moves))

            assertEquals(2L, moved.state.session.programWeek)
            assertEquals(
                2L,
                (moved.effects.single() as RunnerEffect.WriteSession).session.programWeek,
            )
            assertEquals(updatedAt, moved.state.snapshot.updatedAt)
        }

        @Test
        fun `writes nothing where the runner's session didn't move`() {
            val runner = Runner(workoutOf(single("pullups")))

            assertEquals(emptyList<RunnerEffect>(), reslotRunner(runner.state, Reslot("p", moves)).effects)
        }
    }

    /**
     * Today after a Save that removed a week (#461): the removed week's sessions are unplaced, so the
     * place comes from what's still logged against a standing slot. The reviewers' two scenarios.
     */
    @Nested
    inner class Today {
        private fun session(
            id: String,
            week: Long,
            day: String? = null,
        ) = Session(1, id, "w$week", "p", week, day, "2026-11-0${id.last()}T10:00:00.000Z", "x", emptyList())

        /** [log] newest first, carried through the Save that turned [before] into [edit]'s result. */
        private fun nextAfterSave(
            before: Program,
            log: List<Session>,
            edit: (ProgramDraft) -> ProgramDraft,
        ): Slot {
            val draft = edit(programDraftOf(before))
            val after = (submitProgram(draft, before, emptyList()) as ProgramSubmit.Built).program
            val moves = slotMoves(before, draft, after)
            val carried = log.map { it.reslotted("p", moves) ?: it }
            return Slot.of(nextWeekAfter(after, carried))
        }

        @Test
        fun `weeks 1 to 3, trained 1 and 2, week 2 deleted, offers the new week 2`() {
            val program = Program("p", "P", (1L..3L).map { ProgramWeek.Training(it, workoutId = "w$it") })
            val log = listOf(session("s2", 2), session("s1", 1))

            assertEquals(Slot(2, null), nextAfterSave(program, log) { it.deletingWeek(2) })
        }

        @Test
        fun `weeks 1 to 3 of A and B, trained 1A and 1B, week 1 deleted, offers the new 1A`() {
            val program =
                Program(
                    "p",
                    "P",
                    (1L..3L).flatMap {
                        listOf(
                            ProgramWeek.Training(it, "A", "w$it"),
                            ProgramWeek.Training(it, "B", "w$it"),
                        )
                    },
                )
            val log = listOf(session("s2", 1, "B"), session("s1", 1, "A"))

            assertEquals(Slot(1, "A"), nextAfterSave(program, log) { it.deletingWeek(1) })
        }
    }
}
