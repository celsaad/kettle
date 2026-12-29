package com.casco.kettle.shell.system

import androidx.activity.FullyDrawnReporter
import androidx.activity.FullyDrawnReporterOwner
import androidx.activity.compose.LocalFullyDrawnReporterOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.onNodeWithTag
import com.casco.kettle.domain.Library
import com.casco.kettle.shell.files.FakeStoredFiles
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.nav.Destination
import com.casco.kettle.shell.nav.Navigator
import com.casco.kettle.shell.nav.Route
import com.casco.kettle.shell.nav.RouteContent
import com.casco.kettle.shell.nav.shellRule
import com.casco.kettle.shell.nav.showShell
import com.casco.kettle.shell.runner.LocalRunningSession
import com.casco.kettle.shell.runner.PLANK
import com.casco.kettle.shell.runner.RunnerHost
import com.casco.kettle.shell.runner.RunnerView
import com.casco.kettle.shell.runner.planOf
import com.casco.kettle.shell.runner.started
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What only the app's own wiring can break: the screens' suites pass in their own of each. */
@RunWith(RobolectricTestRunner::class)
class ShellServicesTest {
    @get:Rule
    val compose = shellRule()

    @After
    fun idle() = RunnerHost.publish(RunnerView.Idle)

    @Test
    fun `the screens see the session the runner is writing, and only while it runs`() {
        val start = started(PLANK).state
        val seen = mutableListOf<Pair<String?, String?>>()
        compose.showShell(Navigator()) {
            val runner = LocalRunningSession.current
            val id by runner.ids.collectAsState(runner.id)
            seen += id to runner.id
        }
        assertEquals(null to null, seen.last())

        RunnerHost.publish(RunnerView.Running(planOf(PLANK), start.snapshot, start.session))
        compose.waitForIdle()
        assertEquals(start.session.id to start.session.id, seen.last())

        RunnerHost.publish(RunnerView.Idle)
        compose.waitForIdle()
        assertEquals(null to null, seen.last())
    }

    /** The startup benchmark's two hooks (#150), which otherwise only a run on a phone would miss. */
    @Test
    fun `Home reports itself drawn once its library is read, under a resource id`() {
        var drawn = 0
        val reporter =
            object : FullyDrawnReporterOwner {
                override val fullyDrawnReporter = FullyDrawnReporter(Runnable::run) { drawn++ }
            }
        val files =
            object : FakeStoredFiles() {
                override fun library() = Library(1, emptyList(), emptyList(), emptyList())
            }
        val latest = LatestFiles(files, CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined)
        compose.showShell(Navigator(), latest) {
            CompositionLocalProvider(LocalFullyDrawnReporterOwner provides reporter) {
                RouteContent(Route(Destination.Today))
            }
        }
        assertEquals(0, drawn)

        compose.runOnUiThread { latest.reread() }
        compose.waitForIdle()
        assertEquals(1, drawn)

        val home = compose.onNodeWithTag("home-screen").fetchSemanticsNode()
        val nodes = (home.root as ViewRootForTest).view.accessibilityNodeProvider
        assertEquals("home-screen", nodes.createAccessibilityNodeInfo(home.id)?.viewIdResourceName)
    }
}
