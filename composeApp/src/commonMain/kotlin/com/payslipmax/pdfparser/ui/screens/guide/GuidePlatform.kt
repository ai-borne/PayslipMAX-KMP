package com.payslipmax.pdfparser.ui.screens.guide

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.payslipmax.pdfparser.repository.CardImageShare
import com.payslipmax.pdfparser.ui.platform.rememberClipboardCopier
import com.payslipmax.pdfparser.utils.shareText
import com.payslipmax.pdfparser.utils.shareTextViaEmail
import org.koin.compose.getKoin

/**
 * The four things the Guide hands to the device, each only ever called from a button tap: put text on the clipboard, open
 * the system share sheet, open the user's mail app with a message ready (the app never sends it), and, since plan 25, open the
 * share sheet on a rule card image with its caption. A seam so tests can see exactly what would leave, and when. This is the one
 * Guide file that names the email helper and [CardImageShare]; [email] and [shareImage] default to a no-op so a test that does not
 * care cannot reach a real mail app or a real file.
 */
class GuidePlatform(
    val copy: (text: String) -> Unit,
    val share: (text: String, title: String) -> Unit,
    val email: (to: String, subject: String, body: String) -> Unit = { _, _, _ -> },
    val shareImage: (png: ByteArray, caption: String) -> Result<Unit> = { _, _ -> Result.success(Unit) },
)

@Composable
internal fun rememberGuidePlatform(): GuidePlatform {
    val copy = rememberClipboardCopier()
    // The image share is resolved on the tap, not on composition, so a Guide screen needs no binding until an image is sent.
    val koin = getKoin()
    return remember(copy, koin) {
        GuidePlatform(copy = copy, share = ::shareText, email = ::shareTextViaEmail, shareImage = { png, caption -> koin.get<CardImageShare>().share(png, caption) })
    }
}
