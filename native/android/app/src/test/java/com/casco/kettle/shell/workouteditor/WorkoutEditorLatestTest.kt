package com.casco.kettle.shell.workouteditor

import com.casco.kettle.domain.ExerciseConfig
import com.casco.kettle.domain.Library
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
     * The same, with the program on the disk but not yet shown (#610): the check under the library's
     * lock still sees it, nothing is written, and the sheet stays.
     */
    @Test
    fun `checks again under the lock, against a library not yet shown`() {
        val files = show("push-day", Files(workouts = listOf(pushDay())))

        press("Excluir treino")
        files.rewrite { it.copy(programs = listOf(base)) }
        compose.pressDialogButton("Excluir")

        assertEquals(emptyList<Library>(), files.written)
        assertEquals(0, closed)
    }

    /**
     * A write that landed on the disk before it was shown, an adopt before its post, is kept by Save
     * (#610): the edit is applied to the library under the lock, not to the copy on screen.
     */
    @Test
    fun `a Save keeps a write that landed behind the editor`() {
        val files = show("push-day", Files(workouts = listOf(pushDay())))
        val adopted = pullUps.copy(config = (pullUps.config as ExerciseConfig.Reps).copy(targetWeightKg = 20.0))

        type("Nome", "Push day 2")
        files.rewrite { library ->
            library.copy(
                exercises =
                    library.exercises.map {
                        if (it.id ==
                            "pull-ups"
                        ) {
                            adopted
                        } else {
                            it
                        }
                    },
            )
        }
        press("Salvar")

        val written = files.written.single()
        assertEquals(adopted, written.exercises.first { it.id == "pull-ups" })
        assertEquals("Push day 2", written.workouts.single().name)
    }
}
