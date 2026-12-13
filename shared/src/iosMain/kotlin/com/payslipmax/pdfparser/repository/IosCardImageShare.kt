package com.payslipmax.pdfparser.repository

import com.payslipmax.pdfparser.utils.presentIosShare
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/** The shared card image in the temporary directory under one fixed name; iOS says when the share sheet closes, and the file is deleted then. */
@OptIn(ExperimentalForeignApi::class)
class IosCardImageShare(
    private val tempDir: String = NSTemporaryDirectory(),
    // UIKit presents on the main queue only; the image was encoded on a background one. The caption is a second item beside the file.
    private val share: (path: String, caption: String, onDone: () -> Unit) -> Unit = { path, caption, onDone ->
        dispatch_async(dispatch_get_main_queue()) { presentIosShare(listOf(NSURL.fileURLWithPath(path), caption), onDone) }
    },
) : FileCardImageShare() {
    override val path: String get() = "${tempDir.trimEnd('/')}/$CARD_IMAGE_SHARE_FILE_NAME"

    override fun write(png: ByteArray) = FileBackupSink(path).use { it.write(png) }

    override fun present(
        path: String,
        caption: String,
    ) = share(path, caption) { delete(path) }

    override fun delete(path: String) {
        NSFileManager.defaultManager.removeItemAtPath(path, null)
    }
}

actual fun provideCardImageShare(): CardImageShare = IosCardImageShare()
