package com.casco.kettle.shell.importer

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Import's refusals of a broken ladder (#715): a `next:` is checked at the merge, as a workout's
 * `exercise:` is, and the refusal names the ids verbatim. In `pt`, as [ImportScreenTest] is.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-w400dp-h4000dp")
class ImportLaddersTest : ImportHarness() {
    @Test
    fun `refuses a next naming no exercise`() {
        picksText(laddered("{ id: a, name: A, type: reps, config: $REPS, next: b }"))
        val files = chooseFile()

        shown("O exercício \"a\" tem como próximo o exercício desconhecido \"b\"")
        files.nothingWritten()
    }

    @Test
    fun `refuses a next of another type`() {
        picksText(
            laddered(
                "{ id: a, name: A, type: reps, config: $REPS, next: b }",
                "{ id: b, name: B, type: timed_hold, config: { sets: 1, hold_sec_min: 20, rest_sec: 30 } }",
            ),
        )
        val files = chooseFile()

        shown("O exercício \"a\" tem como próximo \"b\", que é de outro tipo")
        files.nothingWritten()
    }

    @Test
    fun `refuses a ladder that loops`() {
        picksText(
            laddered(
                "{ id: a, name: A, type: reps, config: $REPS, next: b }",
                "{ id: b, name: B, type: reps, config: $REPS, next: a }",
            ),
        )
        val files = chooseFile()

        shown("O exercício \"a\" está numa progressão que volta a si mesma")
        files.nothingWritten()
    }

    private fun laddered(vararg exercises: String) =
        "version: 1\nexercises: [${exercises.joinToString()}]\nworkouts: []\nprograms: []\n"

    private companion object {
        const val REPS = "{ sets: 3, target_reps_min: 5, rest_sec: 60 }"
    }
}
