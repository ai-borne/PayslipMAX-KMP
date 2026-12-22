package com.payslipmax.pdfparser.utils

import platform.UIKit.UIActivityViewController
import platform.UIKit.UIWindowScene

/**
 * Opens the share sheet for [items]; [onDone] runs when the sheet closes, whether or not anything was shared.
 *
 * The share sheet is shown in an [OwnWindow], never the key window, which can be a Compose sheet's and goes when that sheet closes.
 */
internal fun presentIosShare(
    items: List<Any>,
    onDone: () -> Unit = {},
    scene: UIWindowScene? = activeWindowScene(),
) {
    // Nothing on screen to share from: answer the caller all the same, so a private file does not stay behind.
    val ownWindow = openOwnWindowIn(scene) ?: return onDone()

    val shareSheet = UIActivityViewController(items, null)
    // UIKit does not keep a window alive; this handler does, until it runs and lets go of it.
    shareSheet.completionWithItemsHandler = { _, _, _, _ ->
        ownWindow.close()
        onDone()
    }
    ownWindow.centerPopoverOf(shareSheet)
    ownWindow.present(shareSheet)
}
