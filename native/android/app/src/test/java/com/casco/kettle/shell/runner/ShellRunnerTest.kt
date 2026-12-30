package com.casco.kettle.shell.runner

import android.content.Context
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.RunnerCommand
import com.casco.kettle.domain.RunnerRecovery
import com.casco.kettle.domain.RunnerState
import com.casco.kettle.domain.Session
import com.casco.kettle.domain.reduceRunner
import com.casco.kettle.shell.files.FakeStoredFiles
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.nav.Destination
import com.casco.kettle.shell.nav.Navigator
import com.casco.kettle.shell.nav.Route
import com.casco.kettle.shell.nav.RouteContent
import com.casco.kettle.shell.nav.shellRule
import com.casco.kettle.shell.nav.showShell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.File

/**
 * The runner's screens on the service's own [RunnerHost] and [LaunchRecovery], as the shell wires them: what
 * their own suites, which pass in a view and hear the commands, can't see break.
 */
@RunWith(RobolectricTestRunner::class)
class ShellRunnerTest {
    @get:Rule
    val compose = shellRule()

    private val plan = planOf(PULLUPS)
    private val first = started(PULLUPS).state
    private val written = mutableListOf<Session>()
    private val files =
        object : FakeStoredFiles() {
            override fun library() = Library(1, RUNNER_EXERCISES, listOf(workoutOf(PULLUPS)), emptyList())

            override fun writeSession(session: Session) {
                written += session
            }
        }

    @After
    fun idle() {
        LaunchRecovery.answered()
        RunnerHost.startEnded()
        RunnerHost.publish(RunnerView.Idle)
    }

    private fun publish(state: RunnerState) {
        RunnerHost.publish(RunnerView.Running(plan, state.snapshot, state.session))
        compose.waitForIdle()
    }

    private fun show(
        navigator: Navigator,
        route: Route,
    ) {
        val latest = LatestFiles(files, CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined)
        latest.reread()
        compose.showShell(navigator, latest) { RouteContent(route) }
    }

    private fun views(): List<View> =
        compose.activity.window.decorView
            .tree()

    private fun View.tree(): List<View> =
        listOf(this) +
            ((this as? ViewGroup)?.let { group -> (0 until group.childCount).map(group::getChildAt) }.orEmpty())
                .flatMap { it.tree() }

    @Test
    fun `the runner says it is on screen, keeps the screen on, and asks before a back ends the session`() {
        publish(first)
        show(Navigator(), Route(Destination.Session))

        assertTrue(RunnerHost.visible)
        assertTrue(views().any { it.keepScreenOn })

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        compose.onNodeWithText("End the session early?").assertExists()
    }

    @Test
    fun `an advance buzzes, and a screen reader hears the step`() {
        val manager = compose.activity.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        shadowOf(manager).setEnabled(true)
        shadowOf(manager).setTouchExplorationEnabled(true)
        publish(first)
        show(Navigator(), Route(Destination.Session))
        shadowOf(Looper.getMainLooper()).idle()

        val heard = shadowOf(manager).sentAccessibilityEvents.flatMap { it.text }
        assertTrue("$heard", heard.any { PULLUPS.name in it })

        val next = reduceRunner(first, RunnerCommand.Advance(first.snapshot.visit), T0).state
        publish(next)
        assertTrue(views().any { shadowOf(it).lastHapticFeedbackPerformed() == HapticFeedbackConstants.CONFIRM })
    }

    @Test
    fun `Finish from the prompt writes the session, drops its state file and closes the prompt`() {
        val found = interrupted()
        show(Navigator(), Route(Destination.Library))

        compose.onNodeWithText("Finish").performClick()
        compose.waitUntil(ANSWER_TIMEOUT_MS) { LaunchRecovery.state.value == null }
        compose.waitForIdle()

        assertEquals(listOf(found.recovery.finished), written)
        assertFalse(File(found.stateFile).exists())
        compose.onNodeWithText("Workout interrupted").assertDoesNotExist()
    }

    @Test
    fun `Resume starts the service, and opens the runner only once it has answered`() {
        interrupted()
        val navigator = Navigator()
        show(navigator, Route(Destination.Library))

        compose.onNodeWithText("Resume").performClick()
        compose.waitForIdle()
        assertEquals(RunnerService.ACTION_RESUME, shadowOf(compose.activity).nextStartedService?.action)
        assertFalse(navigator.runnerShown)

        compose.runOnUiThread {
            RunnerHost.publish(RunnerView.Running(plan, first.snapshot, first.session))
            LaunchRecovery.answered()
        }
        compose.waitForIdle()
        assertTrue(navigator.runnerShown)
    }

    /** The prompt up over a session the process died under. */
    private fun interrupted(): FoundRecovery {
        val stateFile =
            compose.activity.cacheDir
                .resolve("state.json")
                .apply { writeText("{}") }
        return FoundRecovery(
            stateFile.path,
            RunnerRecovery.Prompt(first.snapshot, first.session),
        ).also(LaunchRecovery::ask)
    }
}

/** Long enough for the finish's disk reads on a loaded CI runner. */
private const val ANSWER_TIMEOUT_MS = 5_000L
