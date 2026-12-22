package com.payslipmax.pdfparser.utils

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowLevelNormal
import platform.UIKit.UIWindowScene
import platform.UIKit.popoverPresentationController

/**
 * Opens the share sheet for [items]; [onDone] runs when the sheet closes, whether or not anything was shared.
 *
 * The share sheet gets a window of its own, never the key window: Compose draws its sheets and dialogs in a temporary window, makes that
 * one key, and drops it when the last of them closes, and a share sheet presented from it goes too. The new window sits above everything
 * showing, so a Compose sheet that stays open does not cover the share sheet either.
 */
@OptIn(ExperimentalForeignApi::class)
internal fun presentIosShare(
    items: List<Any>,
    onDone: () -> Unit = {},
    scene: UIWindowScene? = activeWindowScene(),
) {
    // Nothing on screen to share from: answer the caller all the same, so a private file does not stay behind.
    if (scene == null) return onDone()

    val host = UIViewController()
    val window = UIWindow(windowScene = scene)
    window.windowLevel = (scene.windows.maxOfOrNull { (it as UIWindow).windowLevel } ?: UIWindowLevelNormal) + 1
    window.rootViewController = host

    val shareSheet = UIActivityViewController(items, null)
    // UIKit does not keep a window alive; this handler does, until it runs and lets go of it.
    shareSheet.completionWithItemsHandler = { _, _, _, _ ->
        window.setHidden(true)
        window.rootViewController = null
        onDone()
    }
    shareSheet.popoverPresentationController?.let { popover ->
        popover.sourceView = host.view
        val (width, height) = window.bounds.useContents { size.width to size.height }
        popover.sourceRect = CGRectMake(width / 2.0, height / 2.0, 0.0, 0.0)
        popover.permittedArrowDirections = 0u
    }
    window.makeKeyAndVisible()
    host.presentViewController(shareSheet, animated = true, completion = null)
}

private fun activeWindowScene(): UIWindowScene? {
    val scenes = UIApplication.sharedApplication.connectedScenes.filterIsInstance<UIWindowScene>()
    return scenes.firstOrNull { it.activationState == UISceneActivationStateForegroundActive } ?: scenes.firstOrNull()
}
