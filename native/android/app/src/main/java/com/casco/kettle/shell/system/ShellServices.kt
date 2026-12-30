package com.casco.kettle.shell.system

import android.annotation.SuppressLint
import android.content.Context
import android.view.View
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.casco.kettle.domain.Reslot
import com.casco.kettle.shell.export.LocalFileShare
import com.casco.kettle.shell.export.SheetFileShare
import com.casco.kettle.shell.files.storagePaths
import com.casco.kettle.shell.nav.LocalBackHandler
import com.casco.kettle.shell.nav.LocalPredictiveBack
import com.casco.kettle.shell.nav.LocalSystemBack
import com.casco.kettle.shell.nav.LocalWindowGroup
import com.casco.kettle.shell.nav.currentWindowGroup
import com.casco.kettle.shell.runner.HostRunnerControls
import com.casco.kettle.shell.runner.LaunchSessionRecovery
import com.casco.kettle.shell.runner.LocalRunnerControls
import com.casco.kettle.shell.runner.LocalRunnerDevice
import com.casco.kettle.shell.runner.LocalRunningSession
import com.casco.kettle.shell.runner.LocalSessionRecovery
import com.casco.kettle.shell.runner.RunnerHost
import com.casco.kettle.shell.runner.RunnerView
import com.casco.kettle.shell.runner.RunningSession
import com.casco.kettle.shell.runner.ViewRunnerDevice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Android's half of what `:ui`'s screens ask for by interface (#407), provided to [content] in one place, so
 * the activity and a test of the whole shell can't pass in different sets.
 */
@Composable
internal fun ShellServices(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    // Only an activity shows the shell, and its pickers and Play answer to one.
    val activity = checkNotNull(LocalActivity.current) { "The shell is an activity's" }
    val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    CompositionLocalProvider(
        LocalSystemActions provides remember(context, view) { AndroidSystemActions(context, view) },
        LocalFileShare provides remember(activity) { SheetFileShare(activity, storagePaths(activity.filesDir)) },
        LocalSystemPickers provides remember(activity) { AndroidPickers(activity) },
        LocalAppServices provides remember(activity) { AndroidAppServices(activity) },
        LocalRunningSession provides HostRunningSession,
        LocalRunnerControls provides remember(context) { HostRunnerControls(context) },
        LocalRunnerDevice provides remember(view) { ViewRunnerDevice(view) },
        LocalSessionRecovery provides remember(context) { LaunchSessionRecovery(context) },
        LocalDrawnReport provides { ready -> ReportDrawnWhen { ready } },
        LocalSystemBack provides remember(dispatcher) { dispatcher?.let { { it.onBackPressed() } } },
        LocalBackHandler provides { onBack -> BackHandler(onBack = onBack) },
        LocalPredictiveBack provides { enabled, onBack -> GestureBack(enabled, onBack) },
        LocalWindowGroup provides currentWindowGroup(),
        content = content,
    )
}

/** Android's predictive back, as the shell follows it ([LocalPredictiveBack]). */
@SuppressLint("NoCollectCallFound") // [onBack] collects them, in the shell, where lint can't see it.
@Composable
private fun GestureBack(
    enabled: Boolean,
    onBack: suspend (progress: Flow<Float>) -> Unit,
) = PredictiveBackHandler(enabled) { events -> onBack(events.map { it.progress }) }

private class AndroidSystemActions(
    private val context: Context,
    private val view: View,
) : SystemActions {
    override fun copy(text: String) = context.copyToClipboard(text)

    override fun readClipboard() = context.readClipboard()

    override fun confirmCopy(words: String) = view.confirmCopy(words)

    override fun shareText(text: String) = context.shareText(text)

    override fun openLink(url: String) = context.openLink(url)

    override fun notify(words: String) = Toast.makeText(context, words, Toast.LENGTH_LONG).show()
}

/** [RunningSession] as [RunnerHost] has it. */
private object HostRunningSession : RunningSession {
    override val id: String? get() = RunnerHost.runningSessionId

    override val ids: Flow<String?> =
        RunnerHost.view.map { (it as? RunnerView.Running)?.session?.id }.distinctUntilChanged()

    override fun reslot(change: Reslot) {
        RunnerHost.session?.reslot(change)
    }

    override fun idleEndChanged() {
        RunnerHost.session?.limitChanged()
    }
}
