package com.casco.kettle.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

/** The exercise editor's equipment field (#395): what typing suggests, what an add stores, and Save's ceilings. */
class EquipmentEditTest {
    /** The vocabulary as a Portuguese reader sees it. */
    private val pt =
        linkedMapOf("bench" to "Banco", "barbell" to "Barra", "dumbbell" to "Halter", "mat" to "Colchonete")

    private fun exercise(
        id: String,
        vararg equipment: String,
    ) = Exercise(id, id.uppercase(), ExerciseConfig.Rest(1.0), equipment = equipment.toList())

    @Nested
    inner class Suggesting {
        @Test
        fun `a Portuguese name finds the known item its key stores`() {
            assertEquals(
                listOf(EquipmentSuggestion("bench", EquipmentSource.Known)),
                equipmentSuggestions("banc", pt, emptyList(), emptyList()),
            )
        }

        @Test
        fun `the user's own item from another exercise is suggested, before a known one in the same tier`() {
            assertEquals(
                listOf(
                    EquipmentSuggestion("Barra fixa da porta", EquipmentSource.Yours),
                    EquipmentSuggestion("barbell", EquipmentSource.Known),
                ),
                equipmentSuggestions("barra", pt, listOf("Barra fixa da porta"), emptyList()),
            )
        }

        @Test
        fun `nothing the list already has is suggested, by its match key`() {
            assertEquals(
                emptyList<EquipmentSuggestion>(),
                equipmentSuggestions("banco", pt, emptyList(), listOf("Bench")),
            )
        }

        @Test
        fun `nothing shows before a word is typed`() {
            assertEquals(emptyList<EquipmentSuggestion>(), equipmentSuggestions("  ", pt, listOf("Sled"), emptyList()))
        }

        @Test
        fun `the user's own items leave out the known ones and repeats, keeping the first spelling`() {
            val library =
                Library(
                    1,
                    listOf(exercise("a", "Dumbbell", "Door bar"), exercise("b", "door-bar", "Sled")),
                    emptyList(),
                    emptyList(),
                )
            assertEquals(listOf("Door bar", "Sled"), ownEquipment(library, pt.keys))
        }
    }

    @Nested
    inner class Adding {
        private fun add(
            current: List<String>,
            typed: String,
            own: List<String> = emptyList(),
        ) = addEquipment(current, typed, pt, own)

        @Test
        fun `a known item typed in any spelling stores its key`() {
            assertEquals(EquipmentAdd.Added(listOf("dumbbell")), add(emptyList(), " Dumbbell "))
        }

        @Test
        fun `a known item typed by its name in the reader's language stores its key`() {
            assertEquals(EquipmentAdd.Added(listOf("bench")), add(emptyList(), "banco"))
        }

        @Test
        fun `a translated name of an item already listed does nothing`() {
            assertEquals(EquipmentAdd.Unchanged, add(listOf("dumbbell"), "Halter"))
        }

        @Test
        fun `free text stores as typed, trimmed`() {
            assertEquals(EquipmentAdd.Added(listOf("mat", "Foam Thing")), add(listOf("mat"), "  Foam Thing "))
        }

        @Test
        fun `text matching one of the user's own items stores that spelling`() {
            assertEquals(EquipmentAdd.Added(listOf("Door bar")), add(emptyList(), "door-bar", own = listOf("Door bar")))
        }

        @Test
        fun `a line break from a paste is a space, so the item stays one line`() {
            assertEquals(EquipmentAdd.Added(listOf("Foam Thing")), add(emptyList(), "Foam\nThing"))
        }

        @Test
        fun `a duplicate or a blank does nothing`() {
            assertEquals(EquipmentAdd.Unchanged, add(listOf("dumbbell"), "DUMBBELL"))
            assertEquals(EquipmentAdd.Unchanged, add(emptyList(), "   "))
        }

        @Test
        fun `a 21st item is refused`() {
            val twenty = (1..MAX_EQUIPMENT_ITEMS).map { "Item $it" }
            assertEquals(EquipmentAdd.Refused(EquipmentProblem.TooMany), add(twenty, "Sled"))
        }

        @Test
        fun `a 61-character item is refused, and 60 is not`() {
            assertEquals(EquipmentAdd.Refused(EquipmentProblem.TooLong), add(emptyList(), "x".repeat(61)))
            assertEquals(EquipmentAdd.Added(listOf("x".repeat(60))), add(emptyList(), "x".repeat(60)))
        }

        @Test
        fun `length counts code points, as the schema does`() {
            assertEquals(EquipmentAdd.Added(listOf("🏋".repeat(60))), add(emptyList(), "🏋".repeat(60)))
        }
    }

    @Nested
    inner class Saving {
        private val draft = ExerciseDraft("Rest", ExerciseType.Rest, mapOf(ConfigKey.DurationSec to "90"), "")

        private fun submitted(equipment: List<String>) =
            submitExercise(draft.copy(equipment = equipment), null, UnitSystem.METRIC, emptyList())

        @Test
        fun `no equipment saves, since the field is optional`() {
            assertNull(validateEquipment(emptyList()))
            assertEquals(emptyList<String>(), (submitted(emptyList()) as ExerciseSubmit.Built).exercise.equipment)
        }

        @Test
        fun `Save refuses 21 items or a 61-character one`() {
            assertEquals(
                ExerciseSubmit.Refused(ExerciseProblem.Equipment(EquipmentProblem.TooMany)),
                submitted((0..MAX_EQUIPMENT_ITEMS).map { "Item $it" }),
            )
            assertEquals(
                ExerciseSubmit.Refused(ExerciseProblem.Equipment(EquipmentProblem.TooLong)),
                submitted(listOf("x".repeat(61))),
            )
        }

        @Test
        fun `Save writes the list as the adds stored it`() {
            assertEquals(
                listOf("dumbbell", "Foam Thing"),
                (submitted(listOf("dumbbell", "Foam Thing")) as ExerciseSubmit.Built).exercise.equipment,
            )
        }
    }
}
