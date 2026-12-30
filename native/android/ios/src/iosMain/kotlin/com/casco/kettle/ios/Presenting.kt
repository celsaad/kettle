package com.casco.kettle.ios

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.UIKit.UIApplication
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UIKit.popoverPresentationController

/**
 * Shows [sheet], one of the system's own screens, over whatever shows; false where no window is up to show it.
 * Kettle's own sheets are drawn inside the one view controller, so nothing of Kettle's is ever in the way.
 */
internal fun present(sheet: UIViewController): Boolean {
    val top = topController() ?: return false
    anchor(sheet, top)
    top.presentViewController(sheet, animated = true, completion = null)
    return true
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

private fun topController(): UIViewController? {
    val windows =
        UIApplication.sharedApplication.connectedScenes
            .filterIsInstance<UIWindowScene>()
            .flatMap { it.windows.filterIsInstance<UIWindow>() }
    val root = (windows.firstOrNull { it.isKeyWindow() } ?: windows.firstOrNull())?.rootViewController
    // One on its way out would take with it whatever it showed.
    return generateSequence(root) { shown -> shown.presentedViewController?.takeUnless { it.isBeingDismissed() } }
        .lastOrNull()
}
