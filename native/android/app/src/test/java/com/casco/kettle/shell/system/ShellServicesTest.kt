package com.casco.kettle.shell.system

import android.content.Intent
import android.net.Uri
import androidx.activity.BackEventCompat
import androidx.activity.FullyDrawnReporter
import androidx.activity.FullyDrawnReporterOwner
import androidx.activity.compose.LocalFullyDrawnReporterOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.serializeLibraryYaml
import com.casco.kettle.shell.files.FakeStoredFiles
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.files.LocalLatestFiles
import com.casco.kettle.shell.importer.IMPORT_SHARED_PARAM
import com.casco.kettle.shell.importer.SharedLibraryInbox
import com.casco.kettle.shell.importer.sharedLibrary
import com.casco.kettle.shell.nav.Destination
import com.casco.kettle.shell.nav.LocalNavigator
import com.casco.kettle.shell.nav.LocalPredictiveBack
import com.casco.kettle.shell.nav.LocalWindowGroup
import com.casco.kettle.shell.nav.Navigator
import com.casco.kettle.shell.nav.Route
import com.casco.kettle.shell.nav.RouteContent
import com.casco.kettle.shell.nav.ShellView
import com.casco.kettle.shell.nav.WidthGroup
import com.casco.kettle.shell.nav.WindowGroup
import com.casco.kettle.shell.nav.shellRule
import com.casco.kettle.shell.nav.showShell
import com.casco.kettle.shell.runner.Cancellable
import com.casco.kettle.shell.runner.LocalRunningSession
import com.casco.kettle.shell.runner.NO_LOG
import com.casco.kettle.shell.runner.PLANK
import com.casco.kettle.shell.runner.RunnerHost
import com.casco.kettle.shell.runner.RunnerLoop
import com.casco.kettle.shell.runner.RunnerSession
import com.casco.kettle.shell.runner.RunnerStateFile
import com.casco.kettle.shell.runner.RunnerView
import com.casco.kettle.shell.runner.RunningSession
import com.casco.kettle.shell.runner.planOf
import com.casco.kettle.shell.runner.started
import com.casco.kettle.shell.runner.testEffects
import com.casco.kettle.shell.theme.KettleTheme
import kotlinx.coroutines.CancellationException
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

/** What only the app's own wiring can break: the screens' suites pass in their own of each. */
@RunWith(RobolectricTestRunner::class)
class ShellServicesTest {
    @get:Rule
    val compose = shellRule()

    @After
    fun idle() {
        RunnerHost.release(RunnerHost.session)
        RunnerHost.publish(RunnerView.Idle)
    }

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

    @Test
    fun `a new idle limit reaches the session the runner has`() {
        var posts = 0
        val loop =
            object : RunnerLoop {
                override fun post(block: () -> Unit) {
                    posts++
                }

                override fun postDelayed(
                    delayMs: Long,
                    block: () -> Unit,
                ) = Cancellable {}
            }
        val session =
            RunnerSession(
                planOf(PLANK),
                null,
                loop,
                now = { 0L },
                effects = testEffects(RunnerStateFile(compose.activity.cacheDir.path, loop, NO_LOG), writeSession = {}),
                publish = {},
                idleLimitMs = { 0L },
            )
        assertTrue(RunnerHost.adopt(session))
        lateinit var runner: RunningSession
        compose.showShell(Navigator()) { runner = LocalRunningSession.current }

        runner.idleEndChanged()

        assertEquals(1, posts)
    }

    /** The shell lays its tabs out by this (#659), and a foldable opens under it with no new activity. */
    @Test
    fun `the shell is told its window's size, and again as it changes`() {
        var size by mutableStateOf(IntSize(700, 400))
        lateinit var group: WindowGroup
        compose.setContent {
            val real = LocalWindowInfo.current
            val window =
                remember(real) {
                    object : WindowInfo by real {
                        override val containerSize get() = size
                    }
                }
            CompositionLocalProvider(LocalWindowInfo provides window, LocalDensity provides Density(1f)) {
                ShellServices { group = LocalWindowGroup.current }
            }
        }
        compose.waitForIdle()
        assertEquals(WindowGroup(WidthGroup.Medium, short = true), group)

        size = IntSize(900, 900)
        compose.waitForIdle()
        assertEquals(WindowGroup(WidthGroup.Wide, short = false), group)
    }

    @Test
    fun `a back gesture is followed, and taken once it is let go`() {
        val followed = mutableListOf<Float>()
        var taken = 0
        compose.showShell(Navigator()) {
            LocalPredictiveBack.current(true) { progress ->
                progress.collect { followed += it }
                taken++
            }
        }
        val dispatcher = compose.activity.onBackPressedDispatcher

        fun at(progress: Float) = BackEventCompat(0f, 0f, progress, BackEventCompat.EDGE_LEFT)
        compose.runOnUiThread { dispatcher.dispatchOnBackStarted(at(0f)) }
        for (progress in listOf(0.25f, 0.5f)) {
            compose.runOnUiThread { dispatcher.dispatchOnBackProgressed(at(progress)) }
            compose.waitForIdle()
        }
        assertEquals(listOf(0.25f, 0.5f), followed.filter { it > 0f })
        assertEquals(0, taken)

        compose.runOnUiThread { dispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(1, taken)
    }

    @Test
    fun `a cancelled back gesture is not taken`() {
        var cancelled = 0
        var taken = 0
        compose.showShell(Navigator()) {
            LocalPredictiveBack.current(true) { progress ->
                try {
                    progress.collect {}
                    taken++
                } catch (stopped: CancellationException) {
                    cancelled++
                    throw stopped
                }
            }
        }
        val dispatcher = compose.activity.onBackPressedDispatcher
        compose.runOnUiThread {
            dispatcher.dispatchOnBackStarted(BackEventCompat(0f, 0f, 0f, BackEventCompat.EDGE_LEFT))
        }
        compose.waitForIdle()

        compose.runOnUiThread { dispatcher.dispatchOnBackCancelled() }
        compose.waitForIdle()

        assertEquals(1, cancelled)
        assertEquals(0, taken)
    }

    /** Held at a tab's root, back would never leave the app. */
    @Test
    fun `back is left to the system while the shell has nothing to close`() {
        var closable by mutableStateOf(true)
        compose.showShell(Navigator()) { LocalPredictiveBack.current(closable) { it.collect {} } }
        val dispatcher = compose.activity.onBackPressedDispatcher
        assertTrue(dispatcher.hasEnabledCallbacks())

        compose.runOnUiThread { closable = false }
        compose.waitForIdle()

        assertFalse(dispatcher.hasEnabledCallbacks())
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
        val navigator = Navigator()
        // The view as the app builds it, with the screens it draws when it is given none.
        compose.runOnUiThread {
            compose.activity.setContentView(
                ShellView(compose.activity, navigator, theme = { shell ->
                    CompositionLocalProvider(
                        LocalLatestFiles provides latest,
                        LocalNavigator provides navigator,
                        LocalFullyDrawnReporterOwner provides reporter,
                    ) { KettleTheme(darkTheme = false) { ShellServices(shell) } }
                }),
            )
        }
        compose.waitForIdle()
        assertEquals(0, drawn)

        compose.runOnUiThread { latest.reread() }
        compose.waitForIdle()
        assertEquals(1, drawn)

        val home = compose.onNodeWithTag("home-screen").fetchSemanticsNode()
        val nodes = (home.root as ViewRootForTest).view.accessibilityNodeProvider
        assertEquals("home-screen", nodes.createAccessibilityNodeInfo(home.id)?.viewIdResourceName)
    }

    /** The four screens that read [LocalAppServices] and [LocalSystemPickers], neither of which has a default. */
    @Test
    fun `the screens on the system's own pickers and store draw under the shell`() {
        val latest = readLibrary()
        var route by mutableStateOf(Route(Destination.Settings))
        val navigator = Navigator()
        compose.showShell(navigator, latest) { key(route) { RouteContent(route) } }
        val version =
            compose.activity.packageManager
                .getPackageInfo(compose.activity.packageName, 0)
                .versionName
        compose.onNodeWithText(checkNotNull(version), substring = true).assertExists()

        for ((destination, words) in mapOf(
            Destination.Support to "Support Kettle",
            Destination.YourFile to "Take it with you",
            // Its packs are read from the APK's assets, and a file missing there throws.
            Destination.Import to "Starter packs",
        )) {
            compose.runOnUiThread { route = Route(destination) }
            compose.waitForIdle()
            compose.onNodeWithText(words).assertExists()
        }
    }

    /** A `content:` URI crosses `:ui` as text, so its escapes have to come back as they were. */
    @Test
    fun `a file another app shared is read by its own address`() {
        val uri = Uri.parse("content://com.example.files/document/primary%3ADownload%2Fleg%20day.yaml")
        val yaml = serializeLibraryYaml(Library(1, listOf(PLANK), emptyList(), emptyList()))
        shadowOf(compose.activity.contentResolver).registerInputStream(uri, yaml.byteInputStream())
        val shared = checkNotNull(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "text/yaml").sharedLibrary())
        val token = SharedLibraryInbox.process.put(shared)

        compose.showShell(Navigator(), readLibrary()) {
            RouteContent(Route(Destination.Import, mapOf(IMPORT_SHARED_PARAM to token)))
        }

        compose.waitUntil(READ_TIMEOUT_MS) {
            compose.onAllNodesWithText("Download/leg day.yaml", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun readLibrary(): LatestFiles {
        val files =
            object : FakeStoredFiles() {
                override fun library() = Library(1, emptyList(), emptyList(), emptyList())
            }
        return LatestFiles(
            files,
            CoroutineScope(Dispatchers.Unconfined),
            io = Dispatchers.Unconfined,
        ).apply { reread() }
    }
}

/** Long enough for an IO read on a loaded CI runner. */
private const val READ_TIMEOUT_MS = 5_000L
