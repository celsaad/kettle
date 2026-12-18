package com.casco.kettle.shell.workouteditor

import com.casco.kettle.domain.ExerciseConfig
import com.casco.kettle.domain.withExercise
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The workout editor's writes against a library that changed on the disk but isn't shown yet, as an
 * adopt's before its post (#610): each is applied to the library under the lock.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-w400dp-h4000dp")
class WorkoutEditorLatestTest : WorkoutEditorHarness() {
    /**
     * A write that landed on the disk before it was shown, an adopt before its post, is kept by Save
     * (#610): the edit is applied to the library under the lock, not to the copy on screen.
     */
    @Test
    fun `a Save keeps a write that landed behind the editor`() {
        val files = show("push-day", Files(workouts = listOf(pushDay())))

        val adopted = pullUps.copy(config = (pullUps.config as ExerciseConfig.Reps).copy(targetWeightKg = 20.0))

        type("Nome", "Push day 2")
        files.rewrite { it.withExercise(adopted) }
        press("Salvar")

        val written = files.written.single()
        assertEquals(adopted, written.exercises.first { it.id == "pull-ups" })
        assertEquals("Push day 2", written.workouts.single().name)
    }
}
