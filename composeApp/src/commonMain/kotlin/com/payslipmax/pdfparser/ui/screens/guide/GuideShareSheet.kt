package com.payslipmax.pdfparser.ui.screens.guide

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.payslipmax.pdfparser.guide.domain.GuideShareImage
import com.payslipmax.pdfparser.ui.theme.AppDimensions
import com.payslipmax.pdfparser.ui.theme.GuideShareImageStrings
import com.payslipmax.pdfparser.ui.theme.GuideStrings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * What Share offers on a rule card while the image share is on (plan 25, D2): the [image] (full, or lite on a locked card, D1), the
 * [caption] sent beside it (P4), and, for Premium only, today's claim note through [sendNote]. Built from the card's share models and
 * the [GuidePlatform] seam only, so nothing here can reach a note, a figure or a file.
 */
internal class GuideImageShareOffer(
    val image: GuideShareImage,
    val caption: String,
    private val shareImage: (png: ByteArray, caption: String) -> Result<Unit>,
    /** The claim note to the share sheet; null on a locked card, which has no Share as text. */
    val sendNote: (() -> Unit)?,
) {
    /** Hands [png] and the caption to the share sheet and then zeroes [png], whatever happened; true when the sheet took it. */
    fun send(png: ByteArray): Boolean =
        try {
            shareImage(png, caption).isSuccess
        } finally {
            png.fill(0)
        }
}

/** The card's image offer, or null while the flag is off (Share is then today's exactly) and on the TD summary card (D4). */
internal fun GuideCardContent.imageShareOffer(
    platform: GuidePlatform,
    enabled: Boolean,
): GuideImageShareOffer? {
    if (!enabled) return null
    val image = shareImage() ?: return null
    val note = shareNote()
    return GuideImageShareOffer(image, image.caption(), platform.shareImage, note?.let { { platform.share(it, GuideStrings.shareChooserTitle) } })
}

@Composable
internal fun rememberGuideImageShareOffer(
    card: GuideCardContent,
    platform: GuidePlatform,
    enabled: Boolean,
): GuideImageShareOffer? = remember(card, platform, enabled) { card.imageShareOffer(platform, enabled) }

/**
 * The preview sheet: the recorded card drawn scaled to fit, so the preview is the image that will be sent; Share image, and Share as
 * text below it when [offer] has a note. Back and swipe-down close it ([onDismiss]); it holds nothing worth keeping, so nothing is saved.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GuideShareSheet(
    offer: GuideImageShareOffer,
    onDismiss: () -> Unit,
) {
    val capture = rememberShareImageCapture()
    val scope = rememberCoroutineScope()
    var sending by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            modifier = Modifier.navigationBarsPadding().padding(AppDimensions.PaddingMedium),
            verticalArrangement = Arrangement.spacedBy(AppDimensions.SpacingSmall),
        ) {
            Text(GuideShareImageStrings.sheetTitle, style = MaterialTheme.typography.titleMedium)
            Box(Modifier.weight(1f, fill = false).fillMaxWidth(), contentAlignment = Alignment.Center) {
                // The capture first, so the layer is recorded before the preview draws it in the same frame.
                GuideShareImageCapture(offer.image, capture)
                GuideShareImagePreview(capture)
            }
            if (failed) Text(GuideShareImageStrings.shareFailed, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            Button(
                onClick = {
                    sending = true
                    failed = false
                    scope.launch {
                        val sent = offer.send(capture)
                        sending = false
                        if (sent) onDismiss() else failed = true
                    }
                },
                enabled = !sending && capture.fit != null,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(GuideShareImageStrings.shareImage) }
            offer.sendNote?.let { note ->
                OutlinedButton(onClick = {
                    note()
                    onDismiss()
                }, enabled = !sending, modifier = Modifier.fillMaxWidth()) { Text(GuideShareImageStrings.shareAsText) }
            }
        }
    }
}

/** The recorded card, scaled down to fit the room the sheet leaves it; nothing until the card has been laid out once. */
@Composable
private fun GuideShareImagePreview(capture: ShareImageCapture) {
    val fit = capture.fit ?: return
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val ratio = fit.size.width.toFloat() / fit.size.height
        val width = if (constraints.hasBoundedHeight) minOf(maxWidth, maxHeight * ratio) else maxWidth
        Box(
            Modifier
                .size(width, width / ratio)
                .border(AppDimensions.BorderThin, MaterialTheme.colorScheme.outlineVariant)
                .semantics { contentDescription = GuideShareImageStrings.previewDescription }
                .drawBehind { scale(size.width / fit.size.width, pivot = Offset.Zero) { drawLayer(capture.layer) } },
        )
    }
}

/** Snapshots and encodes the recorded card, then [GuideImageShareOffer.send]s it; false when the image could not be made or shared. */
private suspend fun GuideImageShareOffer.send(capture: ShareImageCapture): Boolean {
    val png =
        try {
            capture.png()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return false
        }
    return send(png)
}
