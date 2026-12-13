package com.payslipmax.pdfparser.guide

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import com.payslipmax.pdfparser.guide.domain.GuideShareImage
import com.payslipmax.pdfparser.ui.screens.guide.GuideShareImageCapture
import com.payslipmax.pdfparser.ui.screens.guide.ShareImageCapture
import com.payslipmax.pdfparser.ui.screens.guide.rememberShareImageCapture
import kotlinx.coroutines.runBlocking
import platform.UIKit.UIScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.TimeSource

/**
 * Plan 25 Phase 3. There is no iPhone walk before this feature ships (owner decision D11), and the GraphicsLayer capture, the Skia PNG
 * encode and the iOS system font are what differs on its path, so this is their automated gate on Kotlin/Native: every shipped card
 * fits the 1920 px cap with the iPhone's font, and the tallest is composed, fitted, recorded, snapshotted and encoded within budget.
 */
@OptIn(ExperimentalTestApi::class)
class GuideShareImageIosPerfTest {
    @Test
    fun everyCardFitsAndTheTallestIsCapturedAndEncodedWithinBudgetOnNative() =
        runComposeUiTest {
            val bundle = runBlocking { GuideBundleContract.parseShippedBundle(GuideBundleContract.readShippedBundleText()) }
            var shown by mutableStateOf<GuideShareImage?>(null)
            lateinit var capture: ShareImageCapture
            // The test process's first touch of UIScreen bootstraps UIKit (measured 5.2 s, then 0 ms; the logo's resource lookup reads
            // it). A running app has paid that before any card opens, so it is paid here, untimed, before anything is measured.
            UIScreen.mainScreen.scale
            setContent {
                capture = rememberShareImageCapture()
                Box(Modifier.fillMaxSize()) { shown?.let { GuideShareImageCapture(it, capture) } }
            }

            // Untimed correctness: SF Pro wraps lines differently from Roboto (P3), so the JVM walk does not prove the iPhone's heights.
            val fits =
                GuideShareImageContract.everyShareImage(bundle).map { (id, image) ->
                    shown = image
                    waitForIdle()
                    id to checkNotNull(capture.fit)
                }
            val tallest = GuideShareImageContract.assertEveryImageFits(fits)
            shown = null
            waitForIdle()

            // Timed: opening the card's share (compose, logo, fit loop, record) and the tap that makes the PNG (snapshot, encode).
            val mark = TimeSource.Monotonic.markNow()
            shown = tallest
            waitForIdle()
            val png = runBlocking { capture.png() }
            val elapsedMs = mark.elapsedNow().inWholeMilliseconds

            val (width, height) = GuideShareImageContract.pngSize(png)
            println("share image on Native: ${tallest.title} ${width}x$height, ${png.size} bytes, ${elapsedMs}ms")
            assertEquals(1080, width)
            assertEquals(capture.fit?.size?.height, height, "the PNG is not the card the fit loop laid out")
            assertTrue(height <= 1920, "the tallest card is $height px")
            assertTrue(elapsedMs < BUDGET_MS, "capture and encode took ${elapsedMs}ms, budget ${BUDGET_MS}ms")
        }

    private companion object {
        // 430-450 ms on a developer Mac (2026-12-13). GitHub's shared macOS runners measured up to 2.8x slower than a developer Mac on
        // the Learn walk (GuideLoaderIosPerfTest), so its 3,000 ms margin is used here too: a layout or encode that falls back to a
        // slow path on Native would still be far over it.
        const val BUDGET_MS = 3_000L
    }
}
