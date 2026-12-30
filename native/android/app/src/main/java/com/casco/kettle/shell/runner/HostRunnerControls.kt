package com.casco.kettle.shell.runner

import android.content.Context
import android.os.Build
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.accessibility.AccessibilityManager
import com.casco.kettle.domain.RunnerCommand
import com.casco.kettle.domain.RunnerRecovery
import com.casco.kettle.domain.RunnerStart
import com.casco.kettle.domain.Session
import com.casco.kettle.shell.files.storagePaths
import com.casco.kettle.shell.settings.backUpFinishedSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** [RunnerControls] on [RunnerHost], whose service [context] starts. */
internal class HostRunnerControls(
    private val context: Context,
) : RunnerControls {
    override val view: StateFlow<RunnerView> get() = RunnerHost.view

    override fun open(
        start: RunnerStart?,
        anyway: Boolean,
    ) = RunnerHost.open(context, start, anyway)

    override fun send(command: RunnerCommand) = RunnerHost.send(command)

    override fun leave(): Leave = RunnerHost.leave()

    override fun dismiss() = RunnerHost.dismiss()

    override fun setRunnerVisible(visible: Boolean) = RunnerHost.setRunnerVisible(visible)

    override fun now(): Long = RunnerHost.now()
}

/** [RunnerDevice] through the window [view] is in. */
internal class ViewRunnerDevice(
    private val view: View,
) : RunnerDevice {
    override fun keepAwake(awake: Boolean) {
        view.keepScreenOn = awake
    }

    override fun buzz() {
        view.performHapticFeedback(ADVANCE_HAPTIC)
    }

    override val screenReaderOn: Boolean
        get() {
            val manager = view.context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            return manager?.isTouchExplorationEnabled == true
        }

    override fun announce(words: String) {
        // Deprecated from API 36 for live regions, which speak a node's own changing text; this
        // sentence is on no node, and a hidden one for it would be one more stop to swipe past.
        @Suppress("DEPRECATION")
        view.announceForAccessibility(words)
    }
}

/** [SessionRecovery] on [LaunchRecovery], with the files under [context]'s app. */
internal class LaunchSessionRecovery(
    private val context: Context,
) : SessionRecovery {
    override val current: InterruptedSession? get() = LaunchRecovery.state.value?.interrupted()

    override val changes: Flow<InterruptedSession?> = LaunchRecovery.state.map { it?.interrupted() }

    override fun resume() = LaunchRecovery.resume(context)

    override suspend fun resumed(): Boolean {
        LaunchRecovery.state.first { it !is RecoveryState.Resuming }
        return when (RunnerHost.view.value) {
            is RunnerView.Active, is RunnerView.Completed -> {
                true
            }

            RunnerView.Idle -> {
                Log.w(TAG, "The resume failed; the prompt is back")
                false
            }
        }
    }

    override suspend fun finish(
        asked: RunnerRecovery.Finishable,
        write: suspend (Session) -> Unit,
    ): String? {
        val found =
            LaunchRecovery.state.value
                ?.found
                ?.takeIf { it.recovery == asked } ?: return null
        val app = context.applicationContext
        // Not cancelled with the prompt: a write that lands is shown only by the call that made it, so one
        // cut off after the disk would leave the session running on screen until the app's next return.
        return withContext(NonCancellable) {
            LaunchRecovery.finish(
                found,
                write = write,
                // Off the prompt's scope: a backup the user's folder takes seconds over outlives it.
                backUp = { background.launch { app.backUpFinishedSession() } },
                next = {
                    withContext(Dispatchers.IO) {
                        findRunnerRecovery(
                            runnerStateDir(app.noBackupFilesDir),
                            File(storagePaths(app.filesDir).sessions),
                        )
                    }
                },
            )
        }
    }
}

private fun RecoveryState.interrupted() = InterruptedSession(found.recovery, resuming = this is RecoveryState.Resuming)

private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/** CONFIRM is the medium tick from 30; below it, the closest the platform has. */
private val ADVANCE_HAPTIC =
    if (Build.VERSION.SDK_INT >=
        Build.VERSION_CODES.R
    ) {
        HapticFeedbackConstants.CONFIRM
    } else {
        HapticFeedbackConstants.VIRTUAL_KEY
    }

private const val TAG = "RecoveryPrompt"
