package com.casco.kettle.ios

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.uikit.LocalUIViewController
import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.compose.LifecycleStartEffect
import com.casco.kettle.domain.ThemePreference
import com.casco.kettle.shell.files.DiskFiles
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.files.LibraryAdopt
import com.casco.kettle.shell.files.LibraryGate
import com.casco.kettle.shell.files.LocalLatestFiles
import com.casco.kettle.shell.files.ShippedContent
import com.casco.kettle.shell.files.StoragePaths
import com.casco.kettle.shell.files.adoptTargetWeight
import com.casco.kettle.shell.importer.SharedLibrary
import com.casco.kettle.shell.importer.SharedOpener
import com.casco.kettle.shell.nav.LocalNavigator
import com.casco.kettle.shell.nav.LocalTabReselects
import com.casco.kettle.shell.nav.Navigator
import com.casco.kettle.shell.nav.Route
import com.casco.kettle.shell.nav.RouteContent
import com.casco.kettle.shell.nav.Shell
import com.casco.kettle.shell.nav.Tab
import com.casco.kettle.shell.runner.RunnerHost
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.rememberPreferredDarkTheme
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSSearchPathDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationWillEnterForegroundNotification
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIViewController
import kotlin.experimental.ExperimentalNativeApi
import kotlin.time.Duration.Companion.seconds

/**
 * All that Swift sees of Kettle: the one view controller it shows. The process's one shell, as
 * `MainActivity` is Android's, on the main thread only.
 */
object KettleApp {
    // Never cancelled: it lives as long as the process, which iOS ends without a word.
    private val scope = MainScope()

    private val paths = StoragePaths(documentsDir())
    private val gate = LibraryGate(paths, BundleContent, language = ::appLanguage, log = SystemLog)
    private val files = LatestFiles(DiskFiles(paths), scope, prepared = gate::prepared)

    /** What [LocalTabReselects] carries. One slot, since a tap's scroll replaces the one before it. */
    private val tabReselects =
        MutableSharedFlow<Tab>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    private val navigator = Navigator(onReselect = { tabReselects.tryEmit(it) })
    private var launched = false
    private val backStack = BackStackFile("${cachesDir()}/back-stack")
    private val opened = OpenedFiles(inbox = "${documentsDir()}/Inbox")
    private val sharedOpener = SharedOpener(navigator)
    private val runner =
        QueueLoop().let { soundsLoop ->
            val soundsOn = { DiskFiles(paths).preferences()?.sessionSounds ?: true }
            IosRunner(
                paths,
                "${folder(NSApplicationSupportDirectory)}/runner",
                QueueLoop(),
                SessionCues(soundsLoop, soundsOn),
                soundsLoop,
                LockedAlerts(soundsOn),
            )
        }
    private val services =
        IosAppServices(ShippedContent(BundleContent), ShareSheet(paths, exports = "${cachesDir()}/exports"), opened)

    /**
     * The whole app: the tabs, what is stacked over them, and Kettle's own sheet (#763).
     * It opens on the screens iOS ended it on; what was typed there is lost, as on Android.
     */
    fun viewController(): UIViewController {
        // Before anything composes or reads a string.
        followResolvedLanguage()
        // So the seed and the repair overlap Compose's own start.
        gate.start()
        // Before the first frame, and once: a second view in one process finds everything where it was.
        if (!launched) launch()
        launched = true
        return ComposeUIViewController { App() }
    }

    private fun launch() {
        backStack.take()?.let(navigator::restore)
        LibraryAdopt.adoptTargetWeight = { id, kg -> DiskFiles(paths).adoptTargetWeight(id, kg) }
        LibraryAdopt.onLibraryWritten = files::libraryWritten
        RunnerHost.onSessionWritten = files::sessionWritten
        takeCheckLimit()
        runner.recoverAtLaunch()
        listen(UIApplicationDidEnterBackgroundNotification, runner::left)
        listen(UIApplicationWillEnterForegroundNotification, runner::returned)
        sharedOpener.watch(scope)
    }

    /**
     * What iOS hands Kettle from outside: a file, which opens in Import's preview, held behind a running session
     * (#514), or a `kettle://` link, over whatever shows, the system's own screens included. A link to nowhere is
     * dropped.
     */
    fun open(url: NSURL) {
        if (url.fileURL) {
            dismissPresented()
            return sharedOpener.open(SharedLibrary.File(opened.hold(url)))
        }
        val route = url.absoluteString?.let(Route::fromLink)
        if (route == null) return SystemLog.log("No route at $url; the link goes nowhere")
        dismissPresented()
        navigator.arrive(route)
    }

    @Composable
    private fun App() =
        CompositionLocalProvider(
            LocalLatestFiles provides files,
            LocalNavigator provides navigator,
            LocalTabReselects provides tabReselects,
        ) {
            // The cold start's read, and one on every return, as Android's `rereadOnStart`.
            LifecycleStartEffect(files) {
                files.reread()
                // The screens' ids stay behind: they key what Compose saved for each, and here none of that
                // outlives the process.
                onStopOrDispose { backStack.keep(navigator.saved()) }
            }
            PinSystemScheme(files.preferences?.themePreference)
            val dark = rememberPreferredDarkTheme(paths.preferences, files.preferences, reread = navigator.barShown)
            IosServices(services, runner) {
                KettleTheme(dark) {
                    Shell(navigator) { RouteContent(it) }
                }
            }
        }
}

/**
 * The scheme [preference] pins, for what iOS draws over the app: the keyboard, which otherwise stays light under
 * a Kettle pinned to dark. The status bar already followed the screen under it by itself.
 */
@Composable
private fun PinSystemScheme(preference: ThemePreference?) {
    val controller = LocalUIViewController.current
    LaunchedEffect(controller, preference) {
        controller.view.window?.overrideUserInterfaceStyle =
            when (preference) {
                ThemePreference.LIGHT -> UIUserInterfaceStyle.UIUserInterfaceStyleLight
                ThemePreference.DARK -> UIUserInterfaceStyle.UIUserInterfaceStyleDark
                ThemePreference.SYSTEM, null -> UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified
            }
    }
}

/**
 * `scripts/ios-session-check.sh`'s limit for a forgotten session, in seconds over Settings' minutes, as the
 * launch argument `-idleSeconds`. In a debug build only, as Android's is (#744).
 */
@OptIn(ExperimentalNativeApi::class)
private fun takeCheckLimit() {
    val seconds = NSUserDefaults.standardUserDefaults.integerForKey("idleSeconds")
    if (Platform.isDebugBinary && seconds > 0) RunnerHost.idleLimitOverrideMs = seconds.seconds.inWholeMilliseconds
}

/** Heard before the call that posts it returns, so there is no app left to freeze before it is dealt with. */
private fun listen(
    name: String?,
    heard: () -> Unit,
) {
    NSNotificationCenter.defaultCenter.addObserverForName(name, `object` = null, queue = null) { heard() }
}

private fun documentsDir() = folder(NSDocumentDirectory)

private fun cachesDir() = folder(NSCachesDirectory)

private fun folder(which: NSSearchPathDirectory): String =
    NSSearchPathForDirectoriesInDomains(which, NSUserDomainMask, expandTilde = true).first() as String
