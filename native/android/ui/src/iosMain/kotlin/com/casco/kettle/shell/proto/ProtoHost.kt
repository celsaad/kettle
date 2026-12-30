// PROTOTYPE for #763. Throwaway: never merged. `:ui`'s real shell on files held in memory.
@file:OptIn(ExperimentalForeignApi::class)

package com.casco.kettle.shell.proto

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeUIViewController
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.casco.kettle.domain.CountIn
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.Preferences
import com.casco.kettle.domain.RepsSetLog
import com.casco.kettle.domain.Reslot
import com.casco.kettle.domain.RunnerCommand
import com.casco.kettle.domain.RunnerContext
import com.casco.kettle.domain.RunnerPlan
import com.casco.kettle.domain.RunnerRecovery
import com.casco.kettle.domain.RunnerStart
import com.casco.kettle.domain.RunnerState
import com.casco.kettle.domain.Session
import com.casco.kettle.domain.SessionEntry
import com.casco.kettle.domain.SessionLog
import com.casco.kettle.domain.SupporterState
import com.casco.kettle.domain.ThemePreference
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.domain.isoInstant
import com.casco.kettle.domain.lastLogged
import com.casco.kettle.domain.reduceRunner
import com.casco.kettle.domain.resolveRunnerPlan
import com.casco.kettle.domain.startRunner
import com.casco.kettle.domain.updateCountIn
import com.casco.kettle.shell.files.ContentFiles
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.files.LocalLatestFiles
import com.casco.kettle.shell.files.ShippedContent
import com.casco.kettle.shell.files.StoredFiles
import com.casco.kettle.shell.importer.FilePick
import com.casco.kettle.shell.nav.ArrivalConfirm
import com.casco.kettle.shell.nav.LocalBackHandler
import com.casco.kettle.shell.nav.LocalNavigator
import com.casco.kettle.shell.nav.LocalPredictiveBack
import com.casco.kettle.shell.nav.LocalSystemBack
import com.casco.kettle.shell.nav.Navigator
import com.casco.kettle.shell.nav.ProtoSheetContent
import com.casco.kettle.shell.nav.Route
import com.casco.kettle.shell.nav.RouteContent
import com.casco.kettle.shell.nav.Shell
import com.casco.kettle.shell.runner.FinishBackupState
import com.casco.kettle.shell.runner.InterruptedSession
import com.casco.kettle.shell.runner.Leave
import com.casco.kettle.shell.runner.LocalRunnerControls
import com.casco.kettle.shell.runner.LocalRunnerDevice
import com.casco.kettle.shell.runner.LocalRunningSession
import com.casco.kettle.shell.runner.LocalSessionRecovery
import com.casco.kettle.shell.runner.RunnerControls
import com.casco.kettle.shell.runner.RunnerDevice
import com.casco.kettle.shell.runner.RunnerView
import com.casco.kettle.shell.runner.RunningSession
import com.casco.kettle.shell.runner.SessionRecovery
import com.casco.kettle.shell.support.PurchaseUpdate
import com.casco.kettle.shell.support.StorePurchase
import com.casco.kettle.shell.support.SupporterFile
import com.casco.kettle.shell.support.TipBilling
import com.casco.kettle.shell.system.AppServices
import com.casco.kettle.shell.system.LocalAppServices
import com.casco.kettle.shell.system.LocalSystemActions
import com.casco.kettle.shell.system.LocalSystemPickers
import com.casco.kettle.shell.system.SystemActions
import com.casco.kettle.shell.system.SystemPickers
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleAlertDialog
import com.casco.kettle.shell.theme.DialogAction
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import platform.Foundation.NSBundle
import platform.Foundation.NSDate
import platform.Foundation.NSFileManager
import platform.Foundation.NSLocale
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.preferredLanguages
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIPasteboard
import platform.UIKit.UIViewController

private fun nowMs() = (NSDate().timeIntervalSince1970 * 1000).toLong()

/** What Swift draws and presents from: the stack as text, and the screens Apple's sheets should hold. */
class ProtoState(
    val text: String,
    /** One per screen from the first sheet up; true where it is a sheet, false for a pushed screen over one. */
    val presented: List<Boolean>,
    val appleSheets: Boolean,
    val iphoneSwipe: Boolean,
    val topUnsaved: Boolean,
)

object ProtoHost {
    init {
        // CMP-10830: without this a flick on the grabber reads a tenth of its speed and doesn't close the sheet.
        @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
        androidx.compose.foundation.ComposeFoundationFlags.isDragNodeOffsetDoubleCountingFixEnabled =
            "dragfix" in platform.Foundation.NSProcessInfo.processInfo.arguments
    }

    private val scope = MainScope()
    internal val navigator = Navigator()
    private val content = ShippedContent(BundleContent)
    internal val stored = MemoryFiles(content.seed(NSLocale.preferredLanguages.firstOrNull() as? String))
    internal val files = LatestFiles(stored, scope, io = Dispatchers.Main).also { it.reread() }
    internal val runner = MemoryRunner(scope)
    internal val services = MemoryServices(content)

    /** The tabs and pushed screens, and Kettle's own sheets while those are on. */
    fun base(): UIViewController =
        ComposeUIViewController {
            ProtoLocals {
                Shell(navigator) { RouteContent(it) }
                Ask()
            }
        }

    /** What Apple's sheet number [depth] holds, 0 the lowest. A replaced screen changes in place. */
    fun presented(depth: Int): UIViewController =
        ComposeUIViewController {
            ProtoLocals {
                var last by remember { mutableStateOf(appleStack().getOrNull(depth)) }
                val stack = appleStack()
                // Kept through UIKit's own exit, once the stack has let go of it.
                stack.getOrNull(depth)?.let { last = it }
                val entry = last ?: return@ProtoLocals
                val pushed = entry.route.pushed
                val inset = if (pushed) Modifier.statusBarsPadding() else Modifier
                Box(Modifier.fillMaxSize().background(KettleTheme.colors.background).then(inset)) {
                    key(entry.id) { ProtoSheetContent(entry, top = depth == stack.lastIndex, navigator) { RouteContent(it) } }
                }
                // A dialog of the base's would open behind this sheet, so the top one asks.
                // Its own edge swipe, for a page over a sheet: UIKit shows nothing under a full-screen one to uncover.
                if (pushed) {
                    LocalPredictiveBack.current(depth == stack.lastIndex) {
                        it.collect {}
                        navigator.protoBack()
                    }
                }
                if (depth == stack.lastIndex) ArrivalConfirm(navigator)
            }
        }

    fun watch(onChange: (ProtoState) -> Unit) {
        scope.launch {
            snapshotFlow {
                val stack = navigator.entries.map { it.route.path.substringBefore('?') + if (it.route.pushed) " (page)" else " (sheet)" }
                val runner = if (navigator.runnerShown) listOf("runner") else emptyList()
                ProtoState(
                    text = (listOf(navigator.tab.name) + stack + runner).joinToString(" › ") + Proto.note.let { if (it.isEmpty()) "" else "\n$it" },
                    presented = if (navigator.runnerShown) emptyList() else appleStack().map { !it.route.pushed },
                    appleSheets = Proto.appleSheets,
                    iphoneSwipe = Proto.iphoneSwipe,
                    topUnsaved = false,
                )
            }.collect(onChange)
        }
    }

    fun setAppleSheets(on: Boolean) {
        Proto.appleSheets = on
    }

    fun setIphoneSwipe(on: Boolean) {
        Proto.iphoneSwipe = on
    }

    fun topUnsaved(): Boolean = navigator.entries.lastOrNull()?.let { navigator.protoUnsaved(it.id) } != null

    /** Apple's sheet number [depth] was dragged away: what it held, and anything over it, leaves the stack. */
    fun dismissed(depth: Int) {
        appleStack().drop(depth).reversed().forEach { navigator.close(it.id) }
    }

    /** Back without asking, once Swift's own question was answered. */
    fun back() {
        navigator.back()
    }

    fun open(link: String) {
        Route.fromLink(link)?.let(navigator::arrive)
    }

    internal fun appleStack() =
        if (Proto.appleSheets) navigator.entries.dropWhile { it.route.pushed } else emptyList()

    /** Set by Swift: asks with a system sheet, for Apple's variant. */
    var askInSwift: (() -> Unit)? = null
}

/** Kettle's own dialog over its own sheet; the arrival's words, which say the same thing. */
@Composable
private fun Ask() {
    val asking = Proto.asking ?: return
    if (Proto.appleSheets) {
        LaunchedEffect(asking) {
            Proto.asking = null
            ProtoHost.askInSwift?.invoke()
        }
        return
    }
    KettleAlertDialog(
        title = "Discard unsaved changes?",
        body = "They'll be lost.",
        onDismissRequest = { Proto.asking = null },
        confirm =
            DialogAction("Discard") {
                Proto.asking = null
                ProtoHost.navigator.close(asking.id)
            },
        dismiss = DialogAction("Keep editing") { Proto.asking = null },
    )
}

@Composable
private fun ProtoLocals(content: @Composable () -> Unit) {
    val handlers = remember { mutableListOf<() -> Unit>() }
    CompositionLocalProvider(
        LocalNavigator provides ProtoHost.navigator,
        LocalLatestFiles provides ProtoHost.files,
        LocalSystemBack provides { handlers.lastOrNull()?.invoke() ?: ProtoHost.navigator.protoBack() },
        LocalBackHandler provides { onBack -> ScreenBack(handlers, onBack) },
        LocalPredictiveBack provides { enabled, onBack -> EdgeBack(enabled, onBack) },
        LocalRunnerControls provides ProtoHost.runner,
        LocalRunnerDevice provides NoDevice,
        LocalSessionRecovery provides NothingToRecover,
        LocalRunningSession provides ProtoHost.runner,
        LocalSystemActions provides PasteboardActions,
        LocalAppServices provides ProtoHost.services,
        LocalSystemPickers provides NoPickers,
    ) {
        val dark =
            when (ProtoHost.files.preferences?.themePreference) {
                ThemePreference.DARK -> true
                ThemePreference.LIGHT -> false
                else -> androidx.compose.foundation.isSystemInDarkTheme()
            }
        KettleTheme(dark, content)
    }
}

/** A screen's own back, the runner's: heard by the drawn controls and by the edge swipe. */
@Composable
private fun ScreenBack(
    handlers: MutableList<() -> Unit>,
    onBack: () -> Unit,
) {
    val latest by rememberUpdatedState(onBack)
    androidx.compose.runtime.DisposableEffect(handlers) {
        val handler = { latest() }
        handlers += handler
        onDispose { handlers -= handler }
    }
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), onBackCompleted = { latest() })
}

/** Compose's screen-edge gesture as the shell's followed back. */
@Composable
private fun EdgeBack(
    enabled: Boolean,
    onBack: suspend (Flow<Float>) -> Unit,
) {
    val latest by rememberUpdatedState(onBack)
    val scope = rememberCoroutineScope()
    val state = rememberNavigationEventState(NavigationEventInfo.None)
    val gesture = remember { Gesture() }
    val top = ProtoHost.navigator.entries.lastOrNull()
    // As an iPhone's own sheets do: only a page answers the edge.
    val swipes = !Proto.iphoneSwipe || top?.route?.pushed == true
    NavigationBackHandler(
        state,
        isBackEnabled = enabled && swipes,
        onBackCancelled = {
            Proto.note = "swipe cancelled at ${gesture.percent}%"
            gesture.cancel()
        },
        onBackCompleted = {
            if (gesture.progress != null) Proto.note = "swipe went back at ${gesture.percent}%"
            if (gesture.progress == null) scope.launch { latest(emptyFlow()) } else gesture.complete()
        },
    )
    LaunchedEffect(state) {
        snapshotFlow { state.transitionState }.collect {
            val event = (it as? NavigationEventTransitionState.InProgress)?.latestEvent ?: return@collect
            if (gesture.progress == null) {
                val progress = Channel<Float>(Channel.UNLIMITED)
                gesture.progress = progress
                gesture.job = scope.launch { latest(progress.receiveAsFlow()) }
            }
            gesture.percent = (event.progress * 100).toInt()
            gesture.progress?.trySend(event.progress.coerceAtMost(1f))
        }
    }
}

private class Gesture {
    var progress: Channel<Float>? = null
    var job: Job? = null
    var percent = 0

    fun complete() {
        progress?.close()
        progress = null
    }

    fun cancel() {
        job?.cancel()
        progress = null
    }
}

private object BundleContent : ContentFiles {
    private fun at(path: String) = NSBundle.mainBundle.resourcePath + "/content/" + path

    override fun read(path: String): String =
        checkNotNull(NSString.stringWithContentsOfFile(at(path), NSUTF8StringEncoding, null)) { "No $path in the bundle" }

    override fun list(dir: String): List<String> =
        NSFileManager.defaultManager.contentsOfDirectoryAtPath(at(dir), null).orEmpty().map { it as String }
}

/** The seed and a few weeks of made-up sessions, gone when the app quits. */
class MemoryFiles(
    private var library: Library,
) : StoredFiles {
    private val sessions = sampleSessions().associateBy { it.id }.toMutableMap()
    private var preferences = Preferences(UnitSystem.METRIC, ThemePreference.SYSTEM, false, true, null)

    override fun sessionLog() = SessionLog(sessions.values.sortedByDescending { it.startedAt }, emptyList())

    override fun library(): Library = library

    override fun preferences() = preferences

    override fun deleteSession(id: String) {
        sessions.remove(id)
    }

    override fun writeSession(session: Session) {
        sessions[session.id] = session
    }

    override fun writePreferences(preferences: Preferences) {
        this.preferences = preferences
    }

    override fun writeLibrary(library: Library) {
        this.library = library
    }
}

private const val DAY = 86_400_000L

private fun sampleSessions(): List<Session> =
    (1..14).map { i ->
        val start = nowMs() - i * 2 * DAY
        val (workout, exercises) =
            when (i % 2) {
                0 -> "db-full-body-a" to listOf("db-goblet-squat", "db-floor-press", "db-row")
                else -> "db-full-body-b" to listOf("db-romanian-deadlift", "db-overhead-press")
            }
        val at = isoInstant(start)
        Session(
            1, at.replace(':', '-').replace('.', '-'), workout, null, null, null, at, isoInstant(start + 38 * 60_000),
            exercises.map { SessionEntry.Reps(it, List(3) { RepsSetLog(8L + i % 4, 24.0 - i / 2, 8.0, 90.0) }) },
        )
    }

/** The real engine on a plain loop: enough to see the runner's screens and leave them. */
class MemoryRunner(
    private val scope: CoroutineScope,
) : RunnerControls,
    RunningSession {
    override val view = MutableStateFlow<RunnerView>(RunnerView.Idle)
    private var state: RunnerState? = null
    private var loop: Job? = null

    override fun open(
        start: RunnerStart?,
        anyway: Boolean,
    ) {
        if (view.value !is RunnerView.Idle) return
        val library = ProtoHost.files.library ?: return
        val plan =
            when (val resolved = resolveRunnerPlan(start, library)) {
                is RunnerPlan.Runnable -> resolved
                is RunnerPlan.TooLong -> if (anyway) resolved.plan else return
                else -> return
            }
        var countIn: CountIn? = CountIn(nowMs())
        loop =
            scope.launch {
                while (true) {
                    val counting = countIn
                    if (counting != null) {
                        val update = updateCountIn(counting, nowMs())
                        if (update.done) {
                            countIn = null
                            show(plan, start, startRunner(plan, start, nowMs(), RunnerContext()).state)
                        } else {
                            countIn = update.countIn
                            view.value = RunnerView.CountingIn(plan, start, update.countIn)
                        }
                    } else {
                        state?.let { send(RunnerCommand.TimeUpdate(it.snapshot.visit)) }
                    }
                    delay(100)
                }
            }
    }

    private fun show(
        plan: RunnerPlan.Runnable,
        start: RunnerStart?,
        next: RunnerState,
    ) {
        state = next
        if (next.finished) {
            loop?.cancel()
            ProtoHost.stored.writeSession(next.session)
            ProtoHost.files.reread()
            view.value = RunnerView.Completed(plan, next.session, FinishBackupState.NONE)
        } else {
            view.value = RunnerView.Running(plan, next.snapshot, next.session, start, lastLogged(next))
        }
    }

    override fun send(command: RunnerCommand) {
        val active = view.value as? RunnerView.Active ?: return
        val current = state ?: return
        show(active.plan, active.start, reduceRunner(current, command, nowMs(), RunnerContext()).state)
    }

    override fun leave(): Leave {
        if (view.value is RunnerView.Running) return Leave.RUNNING
        dismiss()
        return Leave.GONE
    }

    override fun dismiss() {
        loop?.cancel()
        state = null
        view.value = RunnerView.Idle
    }

    override fun setRunnerVisible(visible: Boolean) = Unit

    override fun now() = nowMs()

    override val id: String? get() = (view.value as? RunnerView.Running)?.session?.id
    override val ids: Flow<String?> = view.map { (it as? RunnerView.Running)?.session?.id }

    override fun reslot(change: Reslot) = Unit

    override fun idleEndChanged() = Unit
}

class MemoryServices(
    override val content: ShippedContent,
) : AppServices {
    override val version = "prototype"
    override val supporter =
        object : SupporterFile {
            private var state = SupporterState(0, null, null)

            override fun read() = state

            override fun write(state: SupporterState): Boolean {
                this.state = state
                return true
            }
        }

    override fun tipBilling() = NoStore

    override fun reconcileReminder(
        log: SessionLog,
        preferences: Preferences,
    ) = Unit

    override suspend fun readShared(uri: String): FilePick = FilePick.Cancelled
}

object NoStore : TipBilling {
    override suspend fun connect(onUpdate: (PurchaseUpdate) -> Unit) = false

    override suspend fun products() = null

    override suspend fun purchases(): List<StorePurchase>? = null

    override suspend fun consume(purchase: StorePurchase) = false

    override fun launch(sku: String) = Unit

    override fun close() = Unit
}

private object NoPickers : SystemPickers {
    @Composable
    override fun rememberFilePicker(): suspend () -> FilePick = { FilePick.Cancelled }

    @Composable
    override fun rememberBackup() = null

    @Composable
    override fun rememberNotificationAsk(): () -> Unit = {}
}

private object PasteboardActions : SystemActions {
    override fun copy(text: String): Boolean {
        UIPasteboard.generalPasteboard.string = text
        return true
    }

    override fun readClipboard(): String = UIPasteboard.generalPasteboard.string.orEmpty()

    override fun confirmCopy(words: String) = Unit

    override fun shareText(text: String) = false

    override fun openLink(url: String) = false

    override fun notify(words: String) = println("notify: $words")
}

private object NoDevice : RunnerDevice {
    override fun keepAwake(awake: Boolean) = Unit

    override fun buzz() = Unit

    override val screenReaderOn = false

    override fun announce(words: String) = Unit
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
