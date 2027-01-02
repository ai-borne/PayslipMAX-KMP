package com.payslipmax.pdfparser.utils

import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.payslipmax.pdfparser.crypto.ContextHolder
import java.io.File

actual fun shareTextViaEmail(
    to: String,
    subject: String,
    body: String,
) {
    val context = ContextHolder.context ?: return
    val emailIntent =
        Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:")
            putExtra(Intent.EXTRA_EMAIL, arrayOf(to))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
    if (emailIntent.resolveActivity(context.packageManager) != null) {
        emailIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(emailIntent)
    } else {
        shareText(body, subject)
    }
}

actual fun shareText(
    text: String,
    title: String,
) {
    val context = ContextHolder.context ?: return
    val intent =
        Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
    val chooser =
        Intent.createChooser(intent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    context.startActivity(chooser)
}

/** Offers [file] (in the app's cache) to the share sheet by a FileProvider URI; the app never uploads it itself. */
fun shareBackupFile(file: File) = shareCacheFile(file, "application/octet-stream")

/** Offers one scanned order page ([file], a JPEG in the app's cache) to the share sheet; the officer picks the gallery, Files or any app. */
fun shareImageFile(file: File) = shareCacheFile(file, "image/jpeg")

/** Offers a Guide rule card image ([file], a PNG in the app's cache) with its [caption] (title, authority when Premium, store links). */
fun shareCardImageFile(
    file: File,
    caption: String,
) = shareCacheFile(file, "image/png", caption)

/** Offers one representation letter ([file], a PDF in the app's cache), with the letter's subject as the sheet's heading. */
internal fun shareLetterFile(
    file: File,
    title: String,
) = shareCacheFile(file, "application/pdf", title = title)

private fun shareCacheFile(
    file: File,
    mimeType: String,
    text: String? = null,
    title: String = file.name,
) {
    val context = ContextHolder.context ?: throw IllegalStateException("No context")
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    context.startActivity(cacheFileChooser(uri, mimeType, title, text))
}

/** The chooser for one cache file: the file by [uri], read-only, and [text] as its caption only when one is given. */
internal fun cacheFileChooser(
    uri: Uri,
    mimeType: String,
    title: String,
    text: String?,
): Intent {
    val send =
        Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            if (text != null) putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    return Intent.createChooser(send, title).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
