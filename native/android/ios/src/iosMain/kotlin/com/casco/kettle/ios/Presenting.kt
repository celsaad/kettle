package com.casco.kettle.ios

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.UIKit.UIAlertController
import platform.UIKit.UIApplication
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UIKit.popoverPresentationController
import platform.UIKit.transitionCoordinator
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/**
 * Shows [sheet], one of the system's own screens, over whatever shows; false where no window is up to show it.
 * Kettle's own sheets are drawn inside the one view controller, so nothing of Kettle's is ever in the way.
 */
internal fun present(sheet: UIViewController): Boolean {
    val top = topController() ?: return false
    // UIKit only logs what it refuses to show, and a picker nobody sees would never answer, so one asked for while
    // another closes waits for it. Asking after the fact is no use: the picker comes up in its own time.
    val closing = top.presentedViewController?.transitionCoordinator
    if (closing != null) {
        closing.animateAlongsideTransition(null) { dispatch_async(dispatch_get_main_queue()) { present(sheet) } }
    } else {
        anchor(sheet, top)
        top.presentViewController(sheet, animated = true, completion = null)
    }
    return true
}

/**
 * Takes down what [present] put up, for a link or a file that opens under it, as Android's one task drops a picker
 * when a new intent comes in. An alert stays: its notice is said once, and it closes on the screen that opened.
 */
internal fun dismissPresented() {
    val root = rootController()
    val shown = root?.presentedViewController
    if (shown == null || shown is UIAlertController) return
    root.dismissViewControllerAnimated(false, completion = null)
    DocumentPicker.cancel()
}

/** An iPad shows a share sheet as a popover, and stops the app for one that points at nothing. */
@OptIn(ExperimentalForeignApi::class)
private fun anchor(
    sheet: UIViewController,
    top: UIViewController,
) {
    val popover = sheet.popoverPresentationController ?: return
    popover.sourceView = top.view
    popover.sourceRect = top.view.bounds.useContents { CGRectMake(size.width / 2, size.height / 2, 0.0, 0.0) }
    popover.permittedArrowDirections = 0u
}

private fun rootController(): UIViewController? {
    val windows =
        UIApplication.sharedApplication.connectedScenes
            .filterIsInstance<UIWindowScene>()
            .flatMap { it.windows.filterIsInstance<UIWindow>() }
    return (windows.firstOrNull { it.isKeyWindow() } ?: windows.firstOrNull())?.rootViewController
}

/** One on its way out would take with it whatever it showed. */
private fun topController(): UIViewController? =
    generateSequence(rootController()) { shown ->
        shown.presentedViewController?.takeUnless { it.isBeingDismissed() }
    }.lastOrNull()
