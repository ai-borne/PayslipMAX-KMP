package com.payslipmax.pdfparser.utils

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.UIKit.UIApplication
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowLevelNormal
import platform.UIKit.UIWindowScene
import platform.UIKit.popoverPresentationController

/**
 * A window of its own for one screen shown over the app (a share sheet, a PDF preview), never the key window.
 *
 * Compose draws its sheets and dialogs in a temporary window, makes that one key, and drops it when the last of them closes; a screen
 * presented from it goes too. This window sits above everything showing, so a Compose sheet that stays open does not cover the screen
 * either. The one place that rule lives: every iOS share and the Swift PDF preview open through here.
 */
class OwnWindow internal constructor(
    private val window: UIWindow,
    private val host: UIViewController,
) {
    private var closed = false

    /** Shows [controller] over the app. The caller calls [close] when [controller] is dismissed. */
    fun present(controller: UIViewController) {
        window.makeKeyAndVisible()
        host.presentViewController(controller, animated = true, completion = null)
    }

    /** Takes the window off the screen, and lets the app's own window take input again. Safe to call twice. */
    fun close() {
        if (closed) return
        closed = true
        window.setHidden(true)
        window.rootViewController = null
    }

    /** Anchors an iPad popover in the middle of this window, with no arrow, as a sheet; a no-op on iPhone. */
    @OptIn(ExperimentalForeignApi::class)
    internal fun centerPopoverOf(controller: UIViewController) {
        val popover = controller.popoverPresentationController ?: return
        popover.sourceView = host.view
        val (width, height) = window.bounds.useContents { size.width to size.height }
        popover.sourceRect = CGRectMake(width / 2.0, height / 2.0, 0.0, 0.0)
        popover.permittedArrowDirections = 0u
    }
}

/** For Swift, which cannot pass the default scene: null when no scene is on screen. */
fun openOwnWindow(): OwnWindow? = openOwnWindowIn(activeWindowScene())

internal fun openOwnWindowIn(scene: UIWindowScene?): OwnWindow? {
    if (scene == null) return null
    val host = UIViewController()
    val window = UIWindow(windowScene = scene)
    window.windowLevel = (scene.windows.maxOfOrNull { (it as UIWindow).windowLevel } ?: UIWindowLevelNormal) + 1
    window.rootViewController = host
    return OwnWindow(window, host)
}

internal fun activeWindowScene(): UIWindowScene? {
    val scenes = UIApplication.sharedApplication.connectedScenes.filterIsInstance<UIWindowScene>()
    return scenes.firstOrNull { it.activationState == UISceneActivationStateForegroundActive } ?: scenes.firstOrNull()
}
