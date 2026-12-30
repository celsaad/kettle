package com.casco.kettle.shell.runner

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.casco.kettle.domain.RunnerCommand
import com.casco.kettle.domain.RunnerRecovery
import com.casco.kettle.domain.RunnerStart
import com.casco.kettle.domain.Session
import com.casco.kettle.domain.SessionParams
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** What the runner's screens ask by interface, reaching the process's own runner and prompt. */
@RunWith(RobolectricTestRunner::class)
class HostRunnerControlsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val controls = HostRunnerControls(app)
    private val loop = FakeRunnerLoop()

    @After
    fun clear() {
        LaunchRecovery.answered()
        RunnerHost.startEnded()
        RunnerHost.release(RunnerHost.session)
        RunnerHost.publish(RunnerView.Idle)
    }

    /** A session the host holds, counting in. */
    private fun begin() {
        lateinit var session: RunnerSession
        session =
            RunnerSession(
                planOf(PLANK, PULLUPS),
                null,
                loop,
                now = { loop.now },
                effects =
                    testEffects(
                        RunnerStateFile(folder.root.resolve("runner").path, loop, NO_LOG),
                        writeSession = {},
                    ),
                publish = RunnerHost.publisher({ session }) {},
                idleLimitMs = { 0L },
            )
        assertTrue(RunnerHost.adopt(session))
        session.begin()
    }

    @Test
    fun `open starts the service on the workout asked for, saying whether it was Start anyway`() {
        val start = RunnerStart.Planned(SessionParams.Workout("w"))
        for (anyway in listOf(false, true)) {
            controls.open(start, anyway)
            val sent = checkNotNull(shadowOf(app).nextStartedService)
            RunnerHost.startEnded()

            assertEquals(RunnerService.startIntent(app, start, anyway).action, sent.action)
            // Spelled out, not read off [RunnerService.startIntent], which the host builds the intent with.
            assertEquals(anyway, sent.getBooleanExtra("anyway", !anyway))
            assertEquals("w", sent.getStringExtra("param.workoutId"))
        }
    }

    @Test
    fun `leave ends a count-in`() {
        begin()
        assertTrue(controls.view.value is RunnerView.CountingIn)

        assertEquals(Leave.GONE, controls.leave())
        assertEquals(RunnerView.Idle, controls.view.value)
    }

    @Test
    fun `a command reaches the session, and Done puts its completion behind it`() {
        begin()
        loop.advanceBy(3000)
        val running = controls.view.value as RunnerView.Running

        controls.send(RunnerCommand.Finish(running.snapshot.visit))
        assertTrue(controls.view.value is RunnerView.Completed)

        controls.dismiss()
        assertEquals(RunnerView.Idle, controls.view.value)
    }

    @Test
    fun `a Finish for a session no longer asked about leaves the one that is`() {
        val asked = started(PULLUPS).state
        val next = started(PLANK).state
        val held = RunnerRecovery.Prompt(next.snapshot, next.session)
        val stateFile = folder.newFile("next.json")
        LaunchRecovery.ask(FoundRecovery(stateFile.path, held))
        val written = mutableListOf<Session>()
        val recovery = sessionRecovery(app)

        val refused =
            runBlocking { recovery.finish(RunnerRecovery.Prompt(asked.snapshot, asked.session)) { written += it } }

        assertNull(refused)
        assertTrue(written.isEmpty())
        assertTrue(stateFile.exists())
        assertEquals(InterruptedSession(held, resuming = false), recovery.current)
    }
}
