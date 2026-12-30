package com.casco.kettle.shell.runner

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.casco.kettle.domain.ClockAnchor
import com.casco.kettle.domain.IDLE_END_DEFAULT_MINUTES
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.RunnerContext
import com.casco.kettle.domain.RunnerPlan
import com.casco.kettle.domain.RunnerRecovery
import com.casco.kettle.domain.RunnerStart
import com.casco.kettle.domain.RunnerTransition
import com.casco.kettle.domain.idleLimitMsOf
import com.casco.kettle.domain.preferencesOrDefault
import com.casco.kettle.domain.recoveredStart
import com.casco.kettle.domain.resolveRunnerPlan
import com.casco.kettle.domain.resumeRunner
import com.casco.kettle.domain.resumedPlan
import com.casco.kettle.shell.MainActivity
import com.casco.kettle.shell.files.DiskFiles
import com.casco.kettle.shell.files.LibraryAdopt
import com.casco.kettle.shell.files.storagePaths
import com.casco.kettle.shell.i18n.Strings
import com.casco.kettle.shell.i18n.deviceUnitSystem
import com.casco.kettle.shell.nav.routeParams
import com.casco.kettle.shell.nav.runnerStartFrom
import com.casco.kettle.shell.settings.backUpFinishedSession
import com.casco.kettle.shell.widget.NextUpWidgetRefresh
import com.casco.kettle.storage.writeSessionFile
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.session_notification_getReady
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

/**
 * The running session's host (#305): a `health` foreground service that holds the clock through
 * backgrounding, the lock screen and Doze, plays every cue, and is the only writer of the running
 * session's file and its state file (#295).
 *
 * - **Started** from the visible runner before the count-in, which it owns (#297), and resolves the
 *   start again itself, so the screen and the service can't run different plans.
 * - **`START_NOT_STICKY`**, and nothing stops it on a Recents swipe: no `stopWithTask`, and
 *   [onTaskRemoved] is left alone, so the session keeps running (#297). Killed, it isn't restarted:
 *   the state file is the truth, read at the next launch (#307).
 * - **The clock** is `elapsedRealtime()` through one [ClockAnchor], so a clock change can't move a step,
 *   plus a partial wake lock for the session, which an FGS keeps through Doze (#293).
 */
class RunnerService : Service() {
    private lateinit var thread: HandlerThread
    private lateinit var loop: RunnerLoop
    private lateinit var cues: RunnerCues
    private lateinit var anchor: ClockAnchor
    private val main = Handler(Looper.getMainLooper())
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val paths by lazy { storagePaths(filesDir) }
    private var wakeLock: PowerManager.WakeLock? = null

    @Volatile private var session: RunnerSession? = null

    /** Set by [onDestroy], for a start already posted to the runner's thread, which still runs there. */
    @Volatile private var destroyed = false
    private var foreground = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createRunnerChannels(this)
        thread = HandlerThread("runner").also { it.start() }
        loop = HandlerLoop(Handler(thread.looper))
        cues = RunnerCues(this, loop) { DiskFiles(paths).preferences()?.sessionSounds ?: true }
        anchor = ClockAnchor(System.currentTimeMillis(), SystemClock.elapsedRealtime())
        // Not only the activity's: this service writes sessions with none alive.
        NextUpWidgetRefresh.followWrites(this)
        RunnerHost.now = { anchor.wallAt(SystemClock.elapsedRealtime()) }
        scope.launch { RunnerHost.view.collect(::show) }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        // At once, whatever comes next: a service started in the foreground that doesn't say so within
        // seconds is an ANR, and one that stops first is a crash.
        if (!enterForeground(placeholder())) {
            when (intent?.action) {
                ACTION_START -> RunnerHost.startEnded()
                ACTION_RESUME -> LaunchRecovery.resumeFailed(recoveryNow())
            }
            return START_NOT_STICKY
        }
        when (intent?.action) {
            ACTION_START -> {
                val start = runnerStartFrom(intent.params())
                val anyway = intent.getBooleanExtra(EXTRA_ANYWAY, false)
                loop.post { host({ DiskFiles(paths).startOpening(start, anyway) }, refused = RunnerHost::startEnded) }
            }

            ACTION_RESUME -> {
                loop.post {
                    val now = anchor.wallAt(SystemClock.elapsedRealtime())
                    host(
                        { DiskFiles(paths).resumeOpening(now) },
                        refused = { LaunchRecovery.resumeFailed(recoveryNow()) },
                    )
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        destroyed = true
        RunnerHost.release(session)
        // A start this service was sent and never got to, so the next one isn't refused for it (#318).
        RunnerHost.startEnded()
        RunnerHost.now = System::currentTimeMillis
        scope.cancel()
        loop.post {
            // Again behind whatever start was already queued here: one that got past [destroyed] and
            // adopted a session mustn't stay the host's, refusing every start after it (#318).
            RunnerHost.release(session)
            session = null
            cues.close()
        }
        thread.quitSafely()
        wakeLock.releaseIfHeld()
        super.onDestroy()
    }

    /**
     * On the runner's thread: [open]'s session made the one this service and [RunnerHost] run, holding
     * the wake lock, then counted into, or resumed from the launch's prompt (#307). A request landing
     * while this service holds a session attaches instead (#297), checked on its own [session] and not
     * only on [RunnerHost.active], which stays null until the count-in shows (#318); [RunnerHost.adopt]
     * checks again as it takes the new one. Nothing to run stops the service, after [refused].
     */
    private fun host(
        open: () -> Opening?,
        refused: () -> Unit,
    ) {
        if (destroyed || session != null || RunnerHost.active != null) {
            // Unreachable for a resume, which the launch only offers with no session running; answered
            // anyway, so the gate a resume shuts can't stay shut.
            refused()
            return
        }
        val opening = runCatching(open).onFailure { Log.w(TAG, "Couldn't resolve the session", it) }.getOrNull()
        if (opening == null) {
            // The screen resolved it to something it couldn't run either, or the library changed under it.
            Log.w(TAG, "Nothing to run; stopping")
            refused()
            main.post(::stop)
            return
        }
        var current: RunnerSession? = null
        val created =
            RunnerSession(
                opening.plan,
                opening.start,
                loop,
                now = { anchor.wallAt(SystemClock.elapsedRealtime()) },
                effects { current },
                // Only while it's still the session: a finish backup answering after a new session began
                // mustn't put the old completion back over it.
                publish = RunnerHost.publisher({ current }) { main.post(::stop) },
                context = opening.context,
                // Read when it's needed: as a deadline is worked out, off screen on a step waiting on
                // the user, and again as it fires, so a change in Settings applies to the running session.
                // A debug build's session-check can set seconds instead (#744); nothing sets it otherwise.
                idleLimitMs = {
                    idleLimitMs(
                        RunnerHost.idleLimitOverrideMs,
                    ) { DiskFiles(paths).preferences()?.idleEndMinutes }
                },
            )
        current = created
        // Refused by the one thread that adopts while this service already holds a session: not this
        // start's to stop, since that session is still running in it.
        if (!RunnerHost.adopt(created)) {
            refused()
        } else {
            session = created
            created.setRunnerVisible(RunnerHost.visible)
            if (wakeLock?.isHeld != true) wakeLock = sessionWakeLock()
            val rebuilt = opening.rebuilt
            if (rebuilt == null) {
                cues.whenLoaded(SOUNDS_TIMEOUT_MS) { created.begin() }
            } else {
                created.begin(rebuilt)
                // Next on the loop, after the rebuild has settled: answered once the session shows, so a start
                // from here on attaches to it. A rebuild that threw shows nothing, and the prompt comes back.
                loop.post {
                    if (RunnerHost.view.value == RunnerView.Idle) {
                        LaunchRecovery.resumeFailed(recoveryNow())
                        main.post(::stop)
                    } else {
                        LaunchRecovery.answered()
                    }
                }
            }
        }
    }

    /** The effects of [owner]'s session, which the finish backup answers to. */
    private fun effects(owner: () -> RunnerSession?): RunnerEffects {
        val notifications = NotificationManagerCompat.from(this)
        return RunnerEffects(
            writeSession = { writeSessionFile(paths.sessions, it) },
            onSessionWritten = { written -> main.post { RunnerHost.onSessionWritten?.invoke(written) } },
            stateFile = RunnerStateFile(runnerStateDir(noBackupFilesDir), loop),
            sounds = cues,
            alerts =
                StepAlerts(
                    post = { alert -> notifyIfAllowed(ALERT_ID, stepEndNotification(this, alert, openRunner())) },
                    cancel = { notifications.cancel(ALERT_ID) },
                    postIdleEnd = { notifyIfAllowed(ALERT_ID, idleEndNotification(this, openRunner())) },
                ),
            backUp = {
                val app = applicationContext
                background.launch { owner()?.backedUp(app.backUpFinishedSession()) }
            },
            adopt = LibraryAdopt::adoptLoad,
        )
    }

    /** The service's half of each view: the shade while a session is active, and stopping once it isn't. */
    private fun show(view: RunnerView) {
        // The flow replays what it last held, which until this service's session begins may be the last
        // one's completion: not this service's to act on.
        if (session == null) return
        when (view) {
            is RunnerView.Active -> {
                notifyIfAllowed(ONGOING_ID, ongoingNotification(this, ongoingContent(Strings(), view), openRunner()))
            }

            // The shade's notification and the wake lock go with the session; the service waits only for
            // the finish backup, whose answer the completion screen warns from.
            is RunnerView.Completed -> {
                leaveForeground()
                wakeLock.releaseIfHeld()
                if (view.backup != FinishBackupState.PENDING) stop()
            }

            RunnerView.Idle -> {
                stop()
            }
        }
    }

    private fun enterForeground(notification: Notification): Boolean {
        val type =
            if (Build.VERSION.SDK_INT >=
                Build.VERSION_CODES.UPSIDE_DOWN_CAKE
            ) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
            } else {
                0
            }
        return try {
            ServiceCompat.startForeground(this, ONGOING_ID, notification, type)
            foreground = true
            true
        } catch (
            @Suppress("TooGenericExceptionCaught") e: RuntimeException,
        ) {
            // ForegroundServiceStartNotAllowedException and its kin: started from somewhere the platform
            // won't allow. Nothing has been written yet, so stopping costs nothing.
            Log.w(TAG, "Couldn't enter the foreground; stopping", e)
            stopSelf()
            false
        }
    }

    private fun leaveForeground() {
        if (!foreground) return
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        foreground = false
    }

    private fun stop() {
        leaveForeground()
        stopSelf()
    }

    companion object {
        /** On MainActivity's intent: open the runner, attached to the running session. */
        const val EXTRA_OPEN_RUNNER = "com.casco.kettle.shell.OPEN_RUNNER"

        /** Rebuilds the session the launch's prompt asked about (#307), from its state file. */
        const val ACTION_RESUME = "com.casco.kettle.shell.runner.RESUME"

        private const val ACTION_START = "com.casco.kettle.shell.runner.START"
        private const val EXTRA_ANYWAY = "anyway"
        private const val EXTRA_PARAM_PREFIX = "param."

        /** The start as the runner's route carries it, so one reader parses both. */
        fun startIntent(
            context: Context,
            start: RunnerStart?,
            anyway: Boolean,
        ): Intent =
            Intent(context, RunnerService::class.java).setAction(ACTION_START).putExtra(EXTRA_ANYWAY, anyway).apply {
                for ((key, value) in start?.routeParams().orEmpty()) putExtra(EXTRA_PARAM_PREFIX + key, value)
            }

        /**
         * What a process killed under a session leaves behind, cleared, for a launch with no session
         * running (#307). On the S25+ the system kept the dead service's record, still in the
         * foreground, and with it the ongoing notification, which an app's own cancel() can't remove
         * while a foreground service owns it. Stopping that record takes the notification down with it.
         */
        fun clearAfterDeath(context: Context) {
            context.stopService(Intent(context, RunnerService::class.java))
            val notifications = NotificationManagerCompat.from(context)
            notifications.cancel(ONGOING_ID)
            notifications.cancel(ALERT_ID)
        }

        fun resumeIntent(context: Context): Intent = Intent(context, RunnerService::class.java).setAction(ACTION_RESUME)

        private fun Intent.params(): Map<String, String> =
            extras
                ?.keySet()
                .orEmpty()
                .filter { it.startsWith(EXTRA_PARAM_PREFIX) }
                .associate { it.removePrefix(EXTRA_PARAM_PREFIX) to getStringExtra(it).orEmpty() }
    }
}

/** What the service is asked to run: [plan] to count into, or, with [rebuilt], the launch's Resume. */
private class Opening(
    val plan: RunnerPlan.Runnable,
    val start: RunnerStart?,
    val context: RunnerContext,
    val rebuilt: RunnerTransition? = null,
)

/** [start] read against the library as it is now, so the screen and the service can't run different plans. */
private fun DiskFiles.startOpening(
    start: RunnerStart?,
    anyway: Boolean,
): Opening? {
    val plan =
        when (val resolved = library()?.let { resolveRunnerPlan(start, it) }) {
            is RunnerPlan.Runnable -> resolved
            is RunnerPlan.TooLong -> resolved.plan.takeIf { anyway }
            else -> null
        }
    return plan?.let { Opening(it, start, runnerContext(it)) }
}

/**
 * The session the launch's prompt is resuming (#307), rebuilt from its snapshot, caught up to [now]
 * and paused. The plan's name and pickers come from the library as it is now; its steps are the
 * snapshot's. Null for anything else, which leaves the files as they are for the prompt's Finish.
 */
private fun DiskFiles.resumeOpening(now: Long): Opening? {
    val resuming = LaunchRecovery.state.value as? RecoveryState.Resuming
    val prompt = resuming?.found?.recovery as? RunnerRecovery.Prompt ?: return null
    val plan = resumedPlan(prompt.session, prompt.snapshot, library() ?: NO_LIBRARY)
    val context = runnerContext(plan)
    return Opening(plan, recoveredStart(prompt.session), context, resumeRunner(prompt, now, context))
}

/**
 * What [plan]'s sets open from: the log as it is now, which can't hold the session being run since it
 * has no end yet, and the units as the screen reads them. A log that can't be read opens every set on
 * its target rather than refusing the session: last time is a nicety, the workout isn't.
 */
private fun DiskFiles.runnerContext(plan: RunnerPlan.Runnable): RunnerContext =
    RunnerContext(
        runCatching { sessionLog().logged }
            .onFailure { Log.w(TAG, "Couldn't read the log; sets open on their targets", it) }
            .getOrDefault(emptyList()),
        preferencesOrDefault(preferences(), deviceUnitSystem(Locale.getDefault())).unitSystem,
        plan.loadsSetByProgram,
    )

/** What the launch's prompt would find now, for one put back up after a resume failed (#307). */
private fun Context.recoveryNow(): FoundRecovery? =
    findRunnerRecovery(runnerStateDir(noBackupFilesDir), File(storagePaths(filesDir).sessions))

/** What the shade shows for the instant before the plan has resolved. */
private fun Context.placeholder(): Notification {
    val content =
        RunnerHost.active?.let { ongoingContent(Strings(), it) }
            ?: OngoingContent(
                applicationInfo.loadLabel(packageManager).toString(),
                Strings().getString(Res.string.session_notification_getReady),
                null,
                null,
            )
    return ongoingNotification(this, content, openRunner())
}

/** Back to the running session: MainActivity, with the extra that attaches (#297). */
private fun Context.openRunner(): PendingIntent =
    PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java).putExtra(RunnerService.EXTRA_OPEN_RUNNER, true),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

/** Posts [notification], or nothing where notifications are denied: the session still runs and cues (#296). */
private fun Context.notifyIfAllowed(
    id: Int,
    notification: Notification,
) {
    val allowed =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    if (!allowed) return
    // A post the platform refuses costs the shade, not the session.
    runCatching { NotificationManagerCompat.from(this).notify(id, notification) }
        .onFailure { Log.w(TAG, "Couldn't post a runner notification", it) }
}

private fun PowerManager.WakeLock?.releaseIfHeld() {
    if (this?.isHeld == true) release()
}

/** The session's partial wake lock, held. A ceiling rather than none, so a bug can't hold it forever. */
private fun Context.sessionWakeLock(): PowerManager.WakeLock =
    getSystemService(PowerManager::class.java)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kettle:runner")
        .also { it.acquire(WAKE_LOCK_CEILING_MS) }

// Ids apart from the rest-day reminder's, which is tagged with its own channel anyway.
// scripts/session-check.sh reads both by number, so a change here goes into it too.
private const val ONGOING_ID = 3051
private const val ALERT_ID = 3052
private const val SOUNDS_TIMEOUT_MS = 1000L

/** What a resume names its workout from when the library can't be read: the snapshot still has every step. */
private val NO_LIBRARY = Library(1, emptyList(), emptyList(), emptyList())
private const val WAKE_LOCK_CEILING_MS = 6 * 60 * 60 * 1000L
private const val TAG = "RunnerService"

/**
 * A forgotten session's limit in ms: the debug build's [override] while set (#744), which beats Settings'
 * Off too, else Settings' minutes, read only then, else the default where there's no preferences file.
 */
internal fun idleLimitMs(
    override: Long?,
    minutes: () -> Int?,
): Long = override ?: idleLimitMsOf(minutes() ?: IDLE_END_DEFAULT_MINUTES)
