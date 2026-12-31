package com.casco.kettle.ios

import com.casco.kettle.shell.i18n.Strings
import com.casco.kettle.shell.system.SystemActions
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.common_ok
import kotlinx.cinterop.BetaInteropApi
import platform.Foundation.NSAttributedString
import platform.Foundation.NSURL
import platform.Foundation.create
import platform.UIKit.UIAccessibilityAnnouncementNotification
import platform.UIKit.UIAccessibilityPostNotification
import platform.UIKit.UIAccessibilitySpeechAttributeQueueAnnouncement
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIAlertAction
import platform.UIKit.UIAlertActionStyleDefault
import platform.UIKit.UIAlertController
import platform.UIKit.UIAlertControllerStyleAlert
import platform.UIKit.UIApplication
import platform.UIKit.UIPasteboard

/** The clipboard, the share sheet, and what opens outside Kettle, as #764 has them on iOS. */
internal object IosSystemActions : SystemActions {
    override fun copy(text: String): Boolean {
        UIPasteboard.generalPasteboard.string = text
        return true
    }

    /** iOS asks the reader first, and holds the app until they answer. */
    override fun readClipboard(): String? {
        val board = UIPasteboard.generalPasteboard
        // Asked before the read, and needs no permission: text that is there and doesn't come was refused.
        val holdsText = board.hasStrings
        return board.string ?: if (holdsText) null else ""
    }

    /** iOS says nothing of a copy. */
    override fun confirmCopy(words: String) = sayWithVoiceOver(words)

    override fun shareText(text: String) =
        present(UIActivityViewController(activityItems = listOf(text), applicationActivities = null))

    override fun openLink(url: String): Boolean {
        val link = NSURL.URLWithString(url)?.takeIf(UIApplication.sharedApplication::canOpenURL) ?: return false
        UIApplication.sharedApplication.openURL(link, options = emptyMap<Any?, Any?>(), completionHandler = null)
        return true
    }

    /** An alert: iOS has no toast, and the one notice there is, long and about the reader's own log, is rare. */
    override fun notify(words: String) {
        val alert = UIAlertController.alertControllerWithTitle(null, words, UIAlertControllerStyleAlert)
        val ok = Strings().getString(Res.string.common_ok)
        alert.addAction(UIAlertAction.actionWithTitle(ok, UIAlertActionStyleDefault, handler = null))
        if (!present(alert)) SystemLog.log(words)
    }
}

/** Has VoiceOver say [words]. Queued, or it drops them for the button it is still reading. */
@OptIn(BetaInteropApi::class)
internal fun sayWithVoiceOver(words: String) =
    UIAccessibilityPostNotification(
        UIAccessibilityAnnouncementNotification,
        NSAttributedString.create(words, mapOf(UIAccessibilitySpeechAttributeQueueAnnouncement to true)),
    )
