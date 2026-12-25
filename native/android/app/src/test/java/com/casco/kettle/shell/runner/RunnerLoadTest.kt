package com.casco.kettle.shell.runner

import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.casco.kettle.domain.RepsSetLog
import com.casco.kettle.domain.RunnerCommand
import com.casco.kettle.domain.Session
import com.casco.kettle.domain.SessionEntry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The reps set's load (#410): "Try" for double progression, and both it and last time's adopt sent as one
 * pick of load and reps. When the library takes it is the engine's (`:shared`'s `RunnerAdoptTest`).
 * In `pt`, as [RunnerScreenTest] is.
 */
@RunWith(RobolectricTestRunner::class)
// A phone's size, as RunnerScreenTest's: the runner's screens don't scroll.
@Config(qualifiers = "pt-w411dp-h891dp")
class RunnerLoadTest : RunnerScreenHarness() {
    /** Last session's bench: every set at [reps], at 60 kg. */
    private fun lastBench(reps: Long) =
        Session(
            1,
            "old",
            "w",
            null,
            null,
            null,
            "2026-08-01T10:00:00.000Z",
            "2026-08-01T10:30:00.000Z",
            listOf(SessionEntry.Reps("bench", List(2) { RepsSetLog(reps, 60.0, restTakenSec = 90.0) })),
        )

    @Test
    fun `Try offers the next load once every set reached the top, and picks it`() {
        prior = listOf(lastBench(12))
        show(running(plan(block(bench))))
        button("Tentar 62.5 kg").assertIsTarget().performClick()
        // Adding load starts the reps over from the bottom of the range, as double progression does.
        assertEquals(RunnerCommand.PickLoad(62.5, 8, FIRST_VISIT), sent.last())
    }

    @Test
    fun `last time's tap takes its reps as well as its load, capped at the top of the range`() {
        prior = listOf(lastBench(10))
        show(running(plan(block(bench))))
        button("Usar a série da última vez, 60 quilogramas, e salvar a carga como novo alvo").performClick()
        assertEquals(RunnerCommand.PickLoad(60.0, 10, FIRST_VISIT), sent.last())
    }

    @Test
    fun `last time's tap below the range takes the reps it did, not the bottom of the range`() {
        // #714: a 6 in 8–12 stays a 6, so the set climbs to its aim a rep at a time.
        prior = listOf(lastBench(6))
        show(running(plan(block(bench))))
        button("Usar a série da última vez, 60 quilogramas, e salvar a carga como novo alvo").performClick()
        assertEquals(RunnerCommand.PickLoad(60.0, 6, FIRST_VISIT), sent.last())
    }

    @Test
    fun `adding a set today keeps Try, since it's last session that has to reach the top`() {
        prior = listOf(lastBench(12))
        show(running(plan(block(bench)), started(plan(block(bench))).withSetAdded()))
        button("Tentar 62.5 kg").assertExists()
    }

    @Test
    fun `no Try when a set fell short of the top last time`() {
        prior = listOf(lastBench(11))
        show(running(plan(block(bench))))
        compose.onNodeWithText("Tentar 62.5 kg").assertDoesNotExist()
        compose.onNodeWithText("Da última vez · 60 kg × 11 repetições").assertExists()
    }
}
