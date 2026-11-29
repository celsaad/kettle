package com.casco.kettle.domain

import com.casco.kettle.domain.ConfigKey.RestSec
import com.casco.kettle.domain.ConfigKey.Sets
import com.casco.kettle.domain.ConfigKey.TargetRepsMin
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

/**
 * The taken-name rule (#609): a name is taken when its slug is another item's id, or another item's
 * name slugged, each kind against its own. The rule's own cases go through [nameTakenBy]; the rest hold
 * that each editor's Save asks it.
 */
class TakenNameTest {
    private val plank = Exercise("plank", "Plank", ExerciseConfig.TimedHold(sets = 3, restSec = 60.0))

    // An id that isn't its name's slug, as a hand-edited file can have it.
    private val hollow = Exercise("hollow-hold", "Banana", ExerciseConfig.TimedHold(sets = 3, restSec = 60.0))
    private val exercises = listOf(plank, hollow)

    private fun takenBy(
        name: String,
        self: Exercise? = null,
        items: List<Exercise> = exercises,
    ) = nameTakenBy(name, items, self, Exercise::id, Exercise::name)

    private fun draft(name: String) =
        ExerciseDraft(name, ExerciseType.Reps, mapOf(Sets to "3", TargetRepsMin to "8", RestSec to "60"), "")

    @Nested
    inner class Rule {
        @Test
        fun `a name whose slug is another item's id is taken`() {
            assertEquals(hollow, takenBy("Hollow hold"))
        }

        @Test
        fun `a name whose slug is another item's name slugged is taken`() {
            assertEquals(hollow, takenBy("banana!"))
        }

        @Test
        fun `case, accents and punctuation fold away`() {
            assertEquals(listOf(plank, plank, plank), listOf("Plank", "plank!", "Plánk").map { takenBy(it) })
        }

        @Test
        fun `a name of its own is free`() {
            assertNull(takenBy("Side plank"))
        }

        @Test
        fun `the item being edited never counts against itself`() {
            assertNull(takenBy("PLANK!", self = plank))
        }

        // Two same-named items from a hand-edited file stay editable: there is no migration.
        @Test
        fun `an unchanged name isn't checked`() {
            val twin = Exercise("plank-2", "Plank", ExerciseConfig.TimedHold(sets = 2, restSec = 30.0))
            assertNull(takenBy(" Plank ", self = twin, items = exercises + twin))
        }

        // Unchanged by slug, not by spelling: fixing a pre-existing twin's case is no new clash.
        @Test
        fun `a case-only rename of a pre-existing twin saves`() {
            val twin = Exercise("plank-2", "Plank", ExerciseConfig.TimedHold(sets = 2, restSec = 30.0))
            val renamed = draftOf(twin, UnitSystem.METRIC).copy(name = "PLANK")
            val saved = submitExercise(renamed, twin, UnitSystem.METRIC, exercises + twin)
            assertEquals("PLANK", (saved as ExerciseSubmit.Built).exercise.name)
        }

        @Test
        fun `a changed name is checked on a rename too`() {
            assertEquals(plank, takenBy("plank", self = hollow))
        }

        @Test
        fun `a name with nothing to slug clashes with no other such name`() {
            val lift = Exercise("lift", "🏋️", ExerciseConfig.TimedHold(sets = 3, restSec = 60.0))
            assertNull(takenBy("💪", self = plank, items = exercises + lift))
        }
    }

    @Nested
    inner class Submits {
        @Test
        fun `an exercise's Save refuses a taken name, naming the exercise that has it`() {
            assertEquals(
                ExerciseSubmit.Refused(ExerciseProblem.NameTaken(plank)),
                submitExercise(draft("Plánk"), null, UnitSystem.METRIC, exercises),
            )
        }

        @Test
        fun `an exercise's rename keeps its own name free`() {
            val edited = submitExercise(draftOf(plank, UnitSystem.METRIC), plank, UnitSystem.METRIC, exercises)
            assertInstanceOf(ExerciseSubmit.Built::class.java, edited)
        }

        @Test
        fun `a workout's Save refuses a taken name`() {
            val pushDay = Workout("push-day", "Push day", emptyList())
            assertEquals(
                WorkoutSubmit.Refused(WorkoutProblem.NameTaken(pushDay)),
                submitWorkout(WorkoutDraft().copy(name = "push day"), null, listOf(pushDay)),
            )
        }

        @Test
        fun `a program's Save refuses a taken name`() {
            val base = Program("base", "Base", listOf(ProgramWeek.Training(1, null, "push-day")))
            val draft = ProgramDraft(name = "BASE").addingWeek(listOf(Workout("push-day", "Push day", emptyList())))
            assertEquals(
                ProgramSubmit.Refused(ProgramProblem.NameTaken(base)),
                submitProgram(draft, null, listOf(base)),
            )
        }

        // Each kind against its own: the editors pass only their own kind's items, so this holds that
        // a workout's Save never hears of the exercises.
        @Test
        fun `a workout named like an exercise is fine`() {
            val built = submitWorkout(WorkoutDraft().copy(name = "Plank"), null, emptyList())
            assertEquals("plank", (built as WorkoutSubmit.Built).workout.id)
        }
    }
}
