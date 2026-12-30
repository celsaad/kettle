package com.casco.kettle.ios

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalWindowInfo
import com.casco.kettle.shell.export.LocalFileShare
import com.casco.kettle.shell.files.ShippedContent
import com.casco.kettle.shell.importer.FilePick
import com.casco.kettle.shell.nav.LocalBackHandler
import com.casco.kettle.shell.nav.LocalPredictiveBack
import com.casco.kettle.shell.nav.LocalSystemBack
import com.casco.kettle.shell.nav.LocalWindowGroup
import com.casco.kettle.shell.nav.windowGroupOf
import com.casco.kettle.shell.runner.LocalRunningSession
import com.casco.kettle.shell.runner.LocalSessionRecovery
import com.casco.kettle.shell.settings.BackupActions
import com.casco.kettle.shell.system.AppServices
import com.casco.kettle.shell.system.LocalAppServices
import com.casco.kettle.shell.system.LocalSystemActions
import com.casco.kettle.shell.system.LocalSystemPickers
import com.casco.kettle.shell.system.ReminderService
import com.casco.kettle.shell.system.SystemActions
import com.casco.kettle.shell.system.SystemPickers
import com.casco.kettle.shell.system.TipServices
import platform.Foundation.NSBundle
import platform.UIKit.UIPasteboard

/**
 * iOS's half of what `:ui`'s screens ask for by interface, provided to [content] in one place, as Android's
 * `ShellServices`. The runner's own two (`LocalRunnerControls`, `LocalRunnerDevice`) are left out, so they
 * throw if anything reads them, until sessions run here (#776).
 */
@Composable
internal fun IosServices(
    app: AppServices,
    content: @Composable () -> Unit,
) = CompositionLocalProvider(
    LocalAppServices provides app,
    LocalSystemActions provides IosSystemActions,
    LocalSystemPickers provides IosPickers,
    LocalFileShare provides ShareNotBuilt,
    LocalRunningSession provides NoSession,
    LocalSessionRecovery provides NothingToRecover,
    LocalSystemBack provides rememberSystemBack(),
    LocalBackHandler provides { onBack -> ScreenBack(onBack) },
    LocalPredictiveBack provides { enabled, onBack -> EdgeBack(enabled, onBack) },
    LocalWindowGroup provides LocalWindowInfo.current.containerDpSize.let { windowGroupOf(it.width, it.height) },
    content = content,
)

/** [AppServices] on the bundle. No tip jar and no reminder yet, so Settings has a row for neither (#764). */
internal class IosAppServices(
    override val content: ShippedContent,
) : AppServices {
    override val version = NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String

    override val tips: TipServices? = null

    override val reminder: ReminderService? = null

    override suspend fun readShared(uri: String): FilePick = FilePick.Failed(NOT_BUILT)
}

/** The clipboard. What leaves the app or opens another is #771's, and until then answers that nothing opened. */
private object IosSystemActions : SystemActions {
    override fun copy(text: String): Boolean {
        UIPasteboard.generalPasteboard.string = text
        return true
    }

    override fun readClipboard(): String = UIPasteboard.generalPasteboard.string.orEmpty()

    override fun confirmCopy(words: String) = Unit

    override fun shareText(text: String) = false

    override fun openLink(url: String) = false

    override fun notify(words: String) = SystemLog.log(words)
}

private object IosPickers : SystemPickers {
    @Composable
    override fun rememberFilePicker(): suspend () -> FilePick = { FilePick.Failed(NOT_BUILT) }

    /** No folder backup yet, so the file sheet has no row for one (#764). */
    @Composable
    override fun rememberBackup(): BackupActions? = null

    /** Nothing here posts a notification yet. */
    @Composable
    override fun rememberNotificationAsk(): () -> Unit = {}
}
