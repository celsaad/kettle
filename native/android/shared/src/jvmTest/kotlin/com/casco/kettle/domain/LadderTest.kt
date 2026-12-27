package com.casco.kettle.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTimeoutPreemptively
import org.junit.jupiter.api.Test
import java.time.Duration
import kotlin.random.Random

/** Exercise ladders (#715): the next and previous rungs as the app reads them, and edits that keep links whole. */
class LadderTest {
    private fun reps(
        id: String,
        next: String? = null,
    ) = Exercise(id, id, ExerciseConfig.Reps(3, 5, 8, restSec = 60.0), next = next)

    private val knee = reps("knee", next = "push")
    private val push = reps("push", next = "diamond")
    private val diamond = reps("diamond")
    private val plank = Exercise("plank", "Plank", ExerciseConfig.TimedHold(3, 30.0, null, 60.0))
    private val ladder = listOf(knee, push, diamond, plank)

    @Test
    fun `next is the exercise the link names, previous the one naming it`() {
        assertEquals(push, nextExercise(knee, ladder))
        assertEquals(null, nextExercise(diamond, ladder))
        assertEquals(knee, previousExercise(push, ladder))
        assertEquals(null, previousExercise(knee, ladder))
    }

    @Test
    fun `a link a later edit left broken reads as none`() {
        // Hand-edited or left by an old file: missing, another type, or itself.
        assertEquals(null, nextExercise(reps("a", next = "gone"), ladder))
        assertEquals(null, nextExercise(reps("a", next = "plank"), ladder))
        val self = reps("a", next = "a")
        assertEquals(null, nextExercise(self, ladder + self))
    }

    @Test
    fun `two exercises naming the same next leave it no single previous`() {
        val also = reps("also", next = "push")
        assertEquals(null, previousExercise(push, ladder + also))
    }

    @Test
    fun `deleting an exercise clears the links that named it, so the file still imports`() {
        val library = Library(1, ladder, emptyList(), emptyList())
        val without = library.withoutExercise("push")
        assertEquals(listOf(reps("knee"), diamond, plank), without.exercises)
        assertEquals(null, ladderProblem(without.exercises))
    }

    @Test
    fun `the picker offers the same type, never itself or one that would loop back`() {
        // From diamond, knee and push both lead to diamond already: picking either closes a loop.
        assertEquals(emptyList<Exercise>(), nextChoices(diamond, ExerciseType.Reps, ladder))
        assertEquals(listOf(diamond), nextChoices(push, ExerciseType.Reps, ladder))
        // A new exercise has no id anything can name yet: every one of its type.
        assertEquals(listOf(knee, push, diamond), nextChoices(null, ExerciseType.Reps, ladder))
    }

    @Test
    fun `Save refuses a next that would loop back, as the merge would`() {
        val draft = draftOf(diamond, UnitSystem.METRIC).copy(next = "knee")
        val refused = submitExercise(draft, diamond, UnitSystem.METRIC, ladder)
        assertEquals(ExerciseSubmit.Refused(ExerciseProblem.Ladder(MergeError.NextLoops("diamond"))), refused)
        val kept = submitExercise(draftOf(knee, UnitSystem.METRIC), knee, UnitSystem.METRIC, ladder)
        assertEquals(ExerciseSubmit.Built(knee), kept)
    }

    @Test
    fun `a new exercise switched to another type drops its next, which only that type could hold`() {
        val draft = ExerciseDraft.New.withDefaults().copy(next = "push")
        assertEquals(null, draft.switchingTo(ExerciseType.TimedHold).next)
        assertEquals("push", draft.switchingTo(ExerciseType.Reps).next)
    }

    /** The loop check as it was: a walk from every exercise, which [ladderProblem] has to agree with. */
    private fun walkedProblem(exercises: List<Exercise>): MergeError? {
        val byId = exercises.associateBy { it.id }
        return exercises.firstNotNullOfOrNull { linkProblem(it, byId) }
    }

    @Test
    fun `the one-pass loop check finds what a walk from every exercise finds`() {
        val random = Random(724)
        repeat(500) {
            val size = random.nextInt(1, 12)
            // Fewer ids than exercises now and then, so a duplicate id's other entry is asked too.
            val ids =
                (0 until size).map {
                    "e${random.nextInt(
                        if (random.nextInt(4) == 0) size / 2 + 1 else size * 4,
                    )}"
                }
            val exercises =
                ids.map { id ->
                    // Mostly links among themselves, some to nothing, some to none: loops, chains and dangling links.
                    val next =
                        when (random.nextInt(6)) {
                            0 -> null
                            1 -> "gone"
                            else -> ids[random.nextInt(size)]
                        }
                    // A hold now and then, so a link to another type is refused first, as it is in the walk.
                    if (random.nextInt(8) == 0) plank.copy(id = id, next = next) else reps(id, next)
                }
            assertEquals(
                walkedProblem(exercises),
                ladderProblem(exercises),
                exercises.joinToString { "${it.id}→${it.next}" },
            )
        }
    }

    /** One chain the length of a big merged library (#724): a walk from every rung made this quadratic. */
    @Test
    fun `a long ladder is checked in one pass`() {
        val rungs = (0 until 50_000).map { reps("r$it", next = if (it < 49_999) "r${it + 1}" else null) }
        assertTimeoutPreemptively(Duration.ofSeconds(2)) { assertEquals(null, ladderProblem(rungs)) }
    }
}
