package com.casco.kettle.domain

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** What counts as unsaved (#766): what a Save would change, not whether the draft was touched. */
class DraftChangesTest {
    private val pullUps =
        Exercise("pull-ups", "Pull-ups", ExerciseConfig.Reps(sets = 4, targetRepsMin = 6, restSec = 90.0))
    private val pushDay = Workout("push-day", "Push day", listOf(WorkoutBlock.ExerciseBlock("pull-ups")))
    private val base = Program("base", "Base", listOf(ProgramWeek.Training(1, workoutId = "push-day")))

    private fun WorkoutDraft.changed(change: WorkoutDraft.() -> WorkoutDraft) = !change().savesSameAs(this)

    private fun ProgramDraft.changed(change: ProgramDraft.() -> ProgramDraft) = !change().savesSameAs(this)

    @Test
    fun `a block added and taken off again changes nothing, and neither does one put back in its place`() {
        val draft = workoutDraftOf(pushDay)
        assertTrue(draft.changed { adding("dips") })
        assertFalse(draft.changed { adding("dips").removing(1) })
        assertFalse(draft.changed { removing(0).adding("pull-ups") })
        assertFalse(workoutDraftOf(null).changed { adding("dips").removing(0) })
    }

    @Test
    fun `a moved block, a changed one and a new name each change a workout`() {
        val draft = workoutDraftOf(pushDay).adding("dips")
        assertTrue(draft.changed { moving(0, 1) })
        assertTrue(draft.changed { withRestLength(1, seconds = 30.0, own = 60.0) })
        assertTrue(draft.changed { copy(name = "Push") })
        assertFalse(draft.changed { copy(name = "Push day ") })
    }

    /** Trimmed as Save trims it, so a stray space asks nothing. */
    @Test
    fun `a circuit's name is compared as Save writes it`() {
        val draft =
            workoutDraftOf(
                null,
            ).addingCircuit(listOf("pull-ups", "dips")).withCircuit(0) { it.copy(name = "Warm-up") }
        assertFalse(draft.changed { withCircuit(0) { it.copy(name = "Warm-up ") } })
        assertTrue(draft.changed { withCircuit(0) { it.copy(name = "Finisher") } })
    }

    @Test
    fun `a week added and taken off again, or its text typed and cleared, changes nothing`() {
        val draft = programDraftOf(base)
        assertTrue(draft.changed { addingWeek(listOf(pushDay)) })
        assertFalse(draft.changed { addingWeek(listOf(pushDay)).removingWeek(1) })
        assertTrue(draft.changed { withNotes(0, "Easy") })
        assertFalse(draft.changed { withNotes(0, "").withDay(0, "") })
        assertTrue(draft.changed { withDay(0, "Day 1") })
    }

    /** Its logged sessions follow a slot by key (`slotMoves`), so a look-alike is not the one taken off. */
    @Test
    fun `a week swapped for an equal one is a change`() {
        assertTrue(programDraftOf(base).changed { removingWeek(0).addingWeek(listOf(pushDay)) })
    }

    @Test
    fun `an exercise's optional field typed and cleared changes nothing`() {
        val draft = ExerciseDraft.New

        fun typed(text: String) = draft.copy(values = draft.values + (ConfigKey.TargetWeightKg to text))
        assertFalse(typed("20").savesSameAs(draft))
        assertTrue(typed("").savesSameAs(draft))
        assertFalse(draft.copy(notes = "Slow").savesSameAs(draft))
        assertFalse(draft.copy(equipment = listOf("Bar")).savesSameAs(draft))
    }

    @Test
    fun `an override's form is changed by what's typed, until it's cleared`() {
        val opened = OverrideForm.adding(OverrideEditTarget.Exercise(pullUps), UnitSystem.METRIC)

        fun typed(text: String) = opened.copy(values = opened.values + (ConfigKey.TargetWeightKg to text))
        assertFalse(typed("45").savesSameAs(opened))
        assertTrue(typed("").savesSameAs(opened))
    }

    @Test
    fun `a session's cleared field is no change, and a removed set is`() {
        val sets = List(2) { RepsSetLog(reps = 8, weightKg = null, rpe = null, restTakenSec = 90.0) }
        val entry = SessionEntry.Reps("pull-ups", sets)
        val opened = listOf(EntryDraft(0, entry, entryToSetForms(entry, UnitSystem.METRIC)))

        fun typed(
            field: EntryField,
            text: String,
        ) = opened.changing(0) { forms -> forms.map { it.copy(values = it.values + (field to text)) } }
        assertTrue(typed(EntryField.Rpe, "").savesSameAs(opened))
        assertFalse(typed(EntryField.Rpe, "8").savesSameAs(opened))
        assertFalse(opened.changing(0) { it.drop(1) }.savesSameAs(opened))
    }
}
