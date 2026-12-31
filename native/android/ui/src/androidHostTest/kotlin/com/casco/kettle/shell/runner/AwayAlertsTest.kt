package com.casco.kettle.shell.runner

import com.casco.kettle.domain.RunnerState
import com.casco.kettle.domain.RunnerStep
import com.casco.kettle.domain.SessionFile
import com.casco.kettle.domain.awaySchedule
import com.casco.kettle.domain.encodeRunnerSnapshot
import com.casco.kettle.domain.idleLimitMsOf
import com.casco.kettle.domain.isoInstant
import com.casco.kettle.storage.readSessionFile
import com.casco.kettle.storage.writeSessionFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The alerts handed over as the app is left, and a forgotten session ended at the next launch (#777). */
class AwayAlertsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val limit = idleLimitMsOf(15)
    private val dir by lazy { folder.root.resolve("runner").path }
    private val sessions by lazy { folder.root.resolve("sessions").path }
    private val leftAt by lazy { LeftAt(dir, NO_LOG) }

    private fun schedule(state: RunnerState) = awaySchedule(state, T0, limit)

    @Test
    fun `says each step's end in Android's words, then that the workout ended`() {
        val schedule = schedule(started(PLANK, PULLUPS).state)
        val alerts = schedule.alerts(room = 63)

        assertEquals(schedule.ends.map { it.at } + schedule.idleEndsAt, alerts.map { it.at })
        // A rest between is no news: the first hold hands over to the plank's next set.
        assertEquals(StepEndAlert(StepEndTitle.HOLD, PLANK.name), alerts.first().step)
        assertEquals(StepEndAlert(StepEndTitle.HOLD, PULLUPS.name), alerts[alerts.size - 2].step)
        assertNull(alerts.last().step)
    }

    @Test
    fun `a chain too long for the phone keeps its first steps and the workout's end`() {
        val schedule = schedule(started(PLANK, PULLUPS).state)
        assertTrue(schedule.ends.size > 1)
        val alerts = schedule.alerts(room = 2)
        assertEquals(listOf(schedule.ends.first().at, schedule.idleEndsAt), alerts.map { it.at })
    }

    /** A process that died with [PULLUPS]' first set on screen, left at T0. */
    private fun killed() =
        started(PULLUPS).state.also {
            writeSessionFile(sessions, it.session)
            folder.root.resolve("runner").mkdirs()
            folder.root.resolve("runner/${it.session.id}.json").writeText(encodeRunnerSnapshot(it.snapshot))
        }

    /** Whether the launch at [now] left something to ask about. */
    private fun asks(now: Long): Boolean {
        val ended = { found: FoundRecovery -> leftAt.endForgotten(found, limit, now, sessions) }
        LaunchRecovery.recoverAtLaunch(dir, sessions, NO_LOG, ended) {}
        return (LaunchRecovery.state.value != null).also { LaunchRecovery.answered() }
    }

    private fun saved(id: String) = (readSessionFile("$sessions/$id.yaml") as SessionFile.Read).session

    @Test
    fun `a launch past the limit ends the workout, at its last activity, and asks nothing`() {
        val dead = killed()
        leftAt.keep(dead.session.id, T0)

        assertFalse(asks(now = T0 + limit))
        assertEquals(isoInstant(dead.snapshot.updatedAt), saved(dead.session.id).endedAt)
        assertEquals(
            emptyList<String>(),
            folder.root
                .resolve("runner")
                .list()
                .orEmpty()
                .toList(),
        )
    }

    @Test
    fun `a launch short of the limit asks`() {
        val dead = killed()
        leftAt.keep(dead.session.id, T0)
        assertTrue(asks(now = T0 + limit - 1))
        assertNull(saved(dead.session.id).endedAt)
    }

    @Test
    fun `one that was never left, or whose word is another's, is asked about`() {
        killed()
        assertTrue(asks(now = T0 + 10 * limit))
        leftAt.keep("another", T0)
        assertTrue(asks(now = T0 + 10 * limit))
        folder.root.resolve("runner/left-at").writeText("?")
        assertTrue(asks(now = T0 + 10 * limit))
    }

    @Test
    fun `one left at a time still to come is asked about`() {
        val dead = killed()
        // Its limit added on would pass the largest number there is, and come out long ago.
        leftAt.keep(dead.session.id, Long.MAX_VALUE)
        assertTrue(asks(now = T0 + 10 * limit))
    }

    @Test
    fun `one that can't be worked out is asked about, and the app opens`() {
        killed()
        LaunchRecovery.recoverAtLaunch(dir, sessions, NO_LOG, ended = { error("no answer") }) {}
        assertTrue(LaunchRecovery.state.value != null)
        LaunchRecovery.answered()
    }

    @Test
    fun `one the disk won't let end is asked about`() {
        val dead = killed()
        leftAt.keep(dead.session.id, T0)
        // Its folder read-only: the file reads, and can't be replaced.
        val held = folder.root.resolve("sessions")
        held.setWritable(false)
        try {
            assertTrue(asks(now = T0 + limit))
        } finally {
            held.setWritable(true)
        }
        assertNull(saved(dead.session.id).endedAt)
    }

    @Test
    fun `the schedule starts from the step on screen`() {
        assertTrue(schedule(started(PULLUPS).state).ends.isEmpty())
        assertTrue(started(PLANK).state.snapshot.step is RunnerStep.Hold)
    }
}
