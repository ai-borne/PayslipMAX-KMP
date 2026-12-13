package com.payslipmax.pdfparser.ui.screens.guide

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import com.payslipmax.pdfparser.guide.domain.GuideShareImage
import com.payslipmax.pdfparser.ui.platform.encodePng
import com.payslipmax.pdfparser.ui.theme.ShareCardDimensions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The shared card image as one recorded drawing (plan 25, Phase 3). [GuideShareImageCapture] records the fitted card into [layer];
 * [png] turns that same recording into the PNG that is sent, so a preview that draws [layer] shows exactly the image that leaves.
 */
@Stable
internal class ShareImageCapture(
    val layer: GraphicsLayer,
) {
    /**
     * The image as last laid out, at the cut level the fit chose, and its size in pixels; null until the card has been laid out once.
     * Snapshot state, so a preview can size itself to the image before the layer is drawn.
     */
    var fit: ShareImageFit? by mutableStateOf(null)
        internal set

    /**
     * The recorded card as PNG bytes, 1080 px wide (D6). The snapshot is taken on the caller's thread, the encode runs on
     * [Dispatchers.Default]. Fails loud when nothing has been recorded yet, rather than sending an empty image.
     */
    suspend fun png(): ByteArray {
        check(layer.size != IntSize.Zero) { "the share card has not been drawn yet" }
        val bitmap = layer.toImageBitmap()
        return withContext(Dispatchers.Default) { bitmap.encodePng() }
    }
}

/** The image the fit loop chose and its size in pixels (1 dp is one pixel on the card, P2). */
internal data class ShareImageFit(
    val image: GuideShareImage,
    val size: IntSize,
)

@Composable
internal fun rememberShareImageCapture(): ShareImageCapture {
    val layer = rememberGraphicsLayer()
    return remember(layer) { ShareImageCapture(layer) }
}

/**
 * Lays [image] out at 1080 px and records it into [capture]'s layer, without drawing it on screen (the preview draws the layer).
 * The fit loop (D5, D6): the full image is measured first and, while it is taller than 1920 px, the next cut level is measured
 * instead, at most [GuideShareImage.Full.MAX_CUT_LEVEL] + 1 passes; a lite image has one. Cuts never reach the title, the answer,
 * the cite or a trust line (P1), so if the deepest cut is still too tall the image keeps its own height rather than lose one of
 * them: the guide's real cards are pinned by a test never to get there. Takes no room in its parent.
 */
@Composable
internal fun GuideShareImageCapture(
    image: GuideShareImage,
    capture: ShareImageCapture,
) {
    SubcomposeLayout { _ ->
        var chosen = image
        var placeable: Placeable? = null
        for (candidate in image.fitCandidates()) {
            chosen = candidate
            placeable =
                subcompose(candidate.slotKey()) {
                    GuideShareImageCard(
                        candidate,
                        Modifier.drawWithContent {
                            // Named rather than a labelled `this`: the Guide's security scan reads "x@y.z" as an e-mail address.
                            val card = this
                            capture.layer.record { card.drawContent() }
                        },
                    )
                }.single().measure(Constraints())
            if (placeable.height <= ShareCardDimensions.MaxHeight.value) break
        }
        val card = checkNotNull(placeable) { "the fit loop measured no card" }
        layout(0, 0) {
            capture.fit = ShareImageFit(chosen, IntSize(card.width, card.height))
            card.place(0, 0)
        }
    }
}

/** The images the fit loop tries, in the owner's cut order (D5): the image as given, then each deeper cut. */
private fun GuideShareImage.fitCandidates(): List<GuideShareImage> =
    when (this) {
        is GuideShareImage.Lite -> listOf(this)
        is GuideShareImage.Full -> (cutLevel..GuideShareImage.Full.MAX_CUT_LEVEL).map(::cut)
    }

/** One composition slot per cut level, so a pass reuses the card it measured before instead of composing it again. */
private fun GuideShareImage.slotKey(): Int = (this as? GuideShareImage.Full)?.cutLevel ?: 0
