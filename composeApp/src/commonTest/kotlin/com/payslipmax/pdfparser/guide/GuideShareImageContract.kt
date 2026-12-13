package com.payslipmax.pdfparser.guide

import com.payslipmax.pdfparser.guide.domain.GuideShareImage
import com.payslipmax.pdfparser.guide.model.GuideBundle
import com.payslipmax.pdfparser.ui.screens.guide.ShareImageFit
import com.payslipmax.pdfparser.ui.screens.guide.cardContent
import com.payslipmax.pdfparser.ui.screens.guide.shareImage
import com.payslipmax.pdfparser.ui.screens.guide.toReady
import kotlin.test.assertContentEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Plan 25 Phase 3: what every platform's capture test reads off the real bundle and off the PNG it sends. Plain loops and byte reads
 * (no regex), so the same helper serves the JVM and the Kotlin/Native timing test.
 */
internal object GuideShareImageContract {
    /** The eight bytes every PNG file starts with. */
    private val PNG_SIGNATURE = byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10)
    private const val IHDR_WIDTH_AT = 16
    private const val IHDR_HEIGHT_AT = 20

    /** The width and height a PNG declares in its IHDR chunk, after checking it is a PNG at all. */
    fun pngSize(png: ByteArray): Pair<Int, Int> {
        assertTrue(png.size > IHDR_HEIGHT_AT + 4, "too short to be a PNG: ${png.size} bytes")
        assertContentEquals(PNG_SIGNATURE, png.copyOfRange(0, PNG_SIGNATURE.size), "not a PNG signature")
        assertContentEquals("IHDR".encodeToByteArray(), png.copyOfRange(12, 16), "the first chunk is not IHDR")
        return png.bigEndianInt(IHDR_WIDTH_AT) to png.bigEndianInt(IHDR_HEIGHT_AT)
    }

    private fun ByteArray.bigEndianInt(at: Int): Int = (0 until 4).fold(0) { acc, i -> (acc shl 8) or (this[at + i].toInt() and 0xFF) }

    /**
     * Every image the shipped cards can share: each card's Premium image and its free one, keyed "<card id>/full" or "/lite". The TD
     * summary card shares none (D4). Each platform measures all of them: the system font differs (P3), so a card's height does too.
     */
    fun everyShareImage(bundle: GuideBundle): List<Pair<String, GuideShareImage>> {
        val index = bundle.toReady().index
        return bundle.cards.flatMap { card ->
            listOf(true, false).mapNotNull { unlocked ->
                assertNotNull(index.cardContent(card.id, unlocked, nowMillis = 0L), card.id).shareImage()?.let { "${card.id}/${if (unlocked) "full" else "lite"}" to it }
            }
        }
    }

    /**
     * D6 on the real data: every shipped image, as this platform's fit loop laid it out, is at most 1920 px tall. The bundle ships
     * inside the app, so this covers every image an officer can send. Returns the tallest, for the capture checks, and logs how many
     * needed a cut, so a content update that starts cutting shows up in the test output.
     */
    fun assertEveryImageFits(fits: List<Pair<String, ShareImageFit>>): GuideShareImage {
        fits.forEach { (id, fit) -> assertTrue(fit.size.height <= MAX_HEIGHT, "$id is ${fit.size.height} px at cut level ${fit.image.cutLevelOrZero()}") }
        val cut = fits.filter { it.second.image.cutLevelOrZero() > 0 }.map { it.first }
        val (tallestId, tallest) = fits.maxBy { it.second.size.height }
        println("share image fit: ${fits.size} images, ${cut.size} cut $cut, tallest $tallestId ${tallest.size.height} px")
        return tallest.image
    }

    private fun GuideShareImage.cutLevelOrZero(): Int = (this as? GuideShareImage.Full)?.cutLevel ?: 0

    private const val MAX_HEIGHT = 1920
}
