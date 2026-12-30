package com.casco.kettle.shell.runner

import com.casco.kettle.domain.RunnerRecovery
import com.casco.kettle.domain.Session
import com.casco.kettle.shell.system.ShellLog
import com.casco.kettle.shell.system.warn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * [SessionRecovery] on [LaunchRecovery], with the state files in [stateDir] and the log in [sessionsDir].
 * [rebuild] asks the runner's host for the Resume, and [backUp] is the finish backup.
 */
class LaunchSessionRecovery(
    private val stateDir: String,
    private val sessionsDir: String,
    private val log: ShellLog,
    private val rebuild: () -> Unit,
    private val backUp: suspend () -> Unit,
) : SessionRecovery {
    override val current: InterruptedSession? get() = LaunchRecovery.state.value?.interrupted()

    override val changes: Flow<InterruptedSession?> = LaunchRecovery.state.map { it?.interrupted() }

    override fun resume() = LaunchRecovery.resume(log, rebuild)

    override suspend fun resumed(): Boolean {
        LaunchRecovery.state.first { it !is RecoveryState.Resuming }
        return when (RunnerHost.view.value) {
            is RunnerView.Active, is RunnerView.Completed -> {
                true
            }

            RunnerView.Idle -> {
                log.warn(TAG, "The resume failed; the prompt is back")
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
        // Not cancelled with the prompt: a write that lands is shown only by the call that made it, so one
        // cut off after the disk would leave the session running on screen until the app's next return.
        return withContext(NonCancellable) {
            LaunchRecovery.finish(
                found,
                log,
                write = write,
                // Off the prompt's scope: a backup the user's folder takes seconds over outlives it.
                backUp = { background.launch { backUp() } },
                next = {
                    withContext(Dispatchers.IO) { findRunnerRecovery(stateDir, sessionsDir, log) }
                },
            )
        }
    }
}

private fun RecoveryState.interrupted() = InterruptedSession(found.recovery, resuming = this is RecoveryState.Resuming)

private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)

private const val TAG = "RecoveryPrompt"
