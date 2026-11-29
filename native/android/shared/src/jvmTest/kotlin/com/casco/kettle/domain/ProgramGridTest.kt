package com.casco.kettle.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * Program detail's weeks (#437): every slot placed against where the program stands, which is
 * `ProgramPlacesTest`'s.
 */
class ProgramGridTest {
    private val program =
        Program(
            "base",
            "Base",
            listOf(
                ProgramWeek.Training(1, "Mon", "a"),
                ProgramWeek.RestDay(1, "Tue"),
                ProgramWeek.Training(
                    2,
                    "Mon",
                    "a",
                    overrides =
                        listOf(
                            ProgramOverride.ExerciseOverride("x", mapOf("sets" to OverrideValue.Numeric(4.0))),
                        ),
                ),
                ProgramWeek.Training(1, "Wed", "b"),
            ),
        )

    /** Weeks by number, slots in file order within one; Behind, Current, Ahead by position alone. */
    @Test
    fun `places every slot of every week against the position`() {
        val grid = programGrid(ProgramPosition(program, 2))

        assertEquals(listOf(1L, 2L), grid.map { it.week })
        assertEquals(
            listOf(SlotPlace.Behind, SlotPlace.Behind, SlotPlace.Current),
            grid[0].slots.map { it.place },
        )
        assertEquals(listOf(false, true, false), grid[0].slots.map { it.rest })
        assertEquals(listOf(SlotPlace.Ahead), grid[1].slots.map { it.place })
        assertEquals(listOf(true), grid[1].slots.map { it.changed })
    }
}
