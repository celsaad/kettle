package com.casco.kettle.shell.nav

import android.annotation.SuppressLint
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.RunnerRecovery
import com.casco.kettle.domain.Session
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.files.LocalLatestFiles
import com.casco.kettle.shell.runner.InterruptedSession
import com.casco.kettle.shell.runner.LocalSessionRecovery
import com.casco.kettle.shell.runner.SessionRecovery
import com.casco.kettle.shell.theme.KettleTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * The shell filling an activity, given [navigator], with each route drawn by [screen]: [ShellTestServices], a
 * light scheme, and the files [files] reads. The app's own harness shows it in the app's one view instead.
 */
internal fun AndroidComposeTestRule<*, out ComponentActivity>.showShell(
    navigator: Navigator,
    files: LatestFiles = readFiles(),
    onSplash: () -> Unit = {},
    before: (ComponentActivity) -> Unit = {},
    screen: @Composable (Route) -> Unit,
): View {
    lateinit var shell: View
    runOnUiThread {
        before(activity)
        shell =
            ComposeView(activity).apply {
                setContent {
                    CompositionLocalProvider(
                        LocalLatestFiles provides files,
                        LocalSplashExit provides onSplash,
                        LocalNavigator provides navigator,
                    ) { KettleTheme(darkTheme = false) { ShellTestServices { Shell(navigator, screen) } } }
                }
            }
        activity.setContentView(shell)
    }
    waitForIdle()
    return shell
}

/** What the shell itself asks for by interface: the activity's back, the window's size, no session to recover. */
@Composable
internal fun ShellTestServices(content: @Composable () -> Unit) {
    val dispatcher = checkNotNull(LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
    CompositionLocalProvider(
        LocalSystemBack provides dispatcher::onBackPressed,
        LocalBackHandler provides { onBack -> BackHandler(onBack = onBack) },
        LocalPredictiveBack provides { enabled, onBack -> GestureBack(enabled, onBack) },
        LocalWindowGroup provides windowGroup(),
        LocalSessionRecovery provides NothingToRecover,
        content = content,
    )
}

@SuppressLint("NoCollectCallFound") // [onBack] collects them, in the shell, where lint can't see it.
@Composable
private fun GestureBack(
    enabled: Boolean,
    onBack: suspend (progress: Flow<Float>) -> Unit,
) = PredictiveBackHandler(enabled) { events -> onBack(events.map { it.progress }) }

/** The window's group by the breakpoints the app's reading is held to (`WindowGroupTest`). */
@Composable
private fun windowGroup(): WindowGroup {
    val size = LocalWindowInfo.current.containerSize
    val (width, height) = with(LocalDensity.current) { size.width.toDp() to size.height.toDp() }
    val group =
        when {
            width >= WIDE_WIDTH_DP.dp -> WidthGroup.Wide
            width >= MEDIUM_WIDTH_DP.dp -> WidthGroup.Medium
            else -> WidthGroup.Compact
        }
    return WindowGroup(group, short = height < 480.dp)
}

private object NothingToRecover : SessionRecovery {
    override val current: InterruptedSession? = null
    override val changes = flowOf(null)

    override fun resume() = Unit

    override suspend fun resumed() = false

    override suspend fun finish(
        asked: RunnerRecovery.Finishable,
        write: suspend (Session) -> Unit,
    ): String? = null
}

/** The shell's motion, which the shell hands the navigator to hear its moves. */
internal val Navigator.motion: ShellMotion get() = moves as ShellMotion
