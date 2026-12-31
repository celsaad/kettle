package com.casco.kettle.shell.runner

import android.content.Context
import androidx.core.content.ContextCompat
import com.casco.kettle.domain.RunnerStart
import com.casco.kettle.shell.files.storagePaths
import com.casco.kettle.shell.settings.backUpFinishedSession
import com.casco.kettle.shell.system.Logcat
import java.io.File

// The common runner's rules on Android: what they ask for is [RunnerService]'s to do, and the files are
// under the app's own directories.

/**
 * Starts [start] in the service, which counts in and resolves it again itself, or attaches to the
 * session already running and ignores [start]. Called from the visible runner, which is what lets a
 * foreground service start (#293). [anyway] is "Start anyway" on a workout too long to run in full.
 */
fun RunnerHost.open(
    context: Context,
    start: RunnerStart?,
    anyway: Boolean = false,
) = open { ContextCompat.startForegroundService(context, RunnerService.startIntent(context, start, anyway)) }

/** [RunnerControls] whose sessions [context] starts in the service. */
internal fun runnerControls(context: Context): RunnerControls =
    HostRunnerControls { start, anyway -> RunnerHost.open(context, start, anyway) }

/** The prompt's Resume, in the service. From the visible prompt, as [open] is from the visible runner. */
fun LaunchRecovery.resume(context: Context) = resume(Logcat) { context.startResume() }

private fun Context.startResume() {
    ContextCompat.startForegroundService(this, RunnerService.resumeIntent(this))
}

/**
 * The launch's recovery with what Android's quiet launch does first: ends what RN's runner left running
 * ([sweepStrandedSessions]), once, with [sweptMarker] saying it's done, then [clearAfterDeath] takes down
 * what the dead service left in the shade.
 */
fun LaunchRecovery.recoverAtLaunch(
    stateDir: File,
    sessionsDir: File,
    sweptMarker: File,
    clearAfterDeath: () -> Unit,
) = recoverAtLaunch(stateDir.path, sessionsDir.path, Logcat) {
    sweepStrandedSessions(stateDir, sessionsDir, sweptMarker)
    clearAfterDeath()
}

/** What the launch's prompt would find now, for one put back up after a resume failed (#307). */
internal fun Context.recoveryNow(): FoundRecovery? =
    findRunnerRecovery(runnerStateDir(noBackupFilesDir).path, storagePaths(filesDir).sessions, Logcat)

/** [SessionRecovery] with the files under [context]'s app, and its Resume in the service. */
internal fun sessionRecovery(context: Context): SessionRecovery {
    val app = context.applicationContext
    return LaunchSessionRecovery(
        runnerStateDir(app.noBackupFilesDir).path,
        storagePaths(app.filesDir).sessions,
        Logcat,
        rebuild = { context.startResume() },
        backUp = { app.backUpFinishedSession() },
    )
}

/**
 * Where the state files live: app-private and outside Auto Backup, since restoring a running
 * session's state onto another phone would offer to resume a workout nobody is doing. Named in one
 * place for the recovery at launch (#307) to read.
 */
fun runnerStateDir(noBackupFilesDir: File): File = noBackupFilesDir.resolve("runner")
