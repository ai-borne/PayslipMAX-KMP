package com.payslipmax.pdfparser.guide

import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.payslipmax.pdfparser.guide.domain.GuideShareImage
import com.payslipmax.pdfparser.guide.domain.GuideShareTrust
import com.payslipmax.pdfparser.testing.FakeCardImageShare
import com.payslipmax.pdfparser.ui.screens.guide.GuideImageShareOffer
import com.payslipmax.pdfparser.ui.screens.guide.GuideShareSheet
import com.payslipmax.pdfparser.ui.theme.GuideShareImageStrings
import com.payslipmax.pdfparser.ui.theme.ShareCardColors
import platform.UIKit.UIScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Plan 25 Phase 5 on Kotlin/Native. There is no iPhone walk before this ships (D11), so this is the automated proof that on iOS the
 * preview sheet draws the recorded card (the brand band at its foot, the white page above) and that Share image hands a 1080 px PNG and
 * the caption to the seam, then closes the sheet.
 */
@OptIn(ExperimentalTestApi::class)
class GuideShareSheetIosTest {
    private val trust = GuideShareTrust(null, amended = false, unverified = false, noOfficialSource = false, replacedOn = null, basis = null)
    private val image = GuideShareImage.Lite("How much", "Food on TD: how much?", "A fixed daily amount.", trust, "2026-11-10")

    @Test
    fun theSheetPreviewsTheRecordedCardAndSharesItsPng() =
        runComposeUiTest {
            // The first UIScreen touch bootstraps UIKit in the bare test process (see GuideShareImageIosPerfTest); pay it up front.
            UIScreen.mainScreen.scale
            val images = FakeCardImageShare()
            var dismissed = 0
            val offer = GuideImageShareOffer(image, "caption", images::share, sendNote = null)
            setContent { GuideShareSheet(offer, onDismiss = { dismissed++ }) }
            waitForIdle()

            val preview = onNodeWithContentDescription(GuideShareImageStrings.previewDescription).captureToImage().toPixelMap()
            val band = preview[preview.width / 2, (preview.height * 0.985f).toInt()]
            val page = preview[4, (preview.height * 0.3f).toInt()]
            assertTrue(band.red < 0.15f && band.green < 0.15f && band.blue < 0.15f, "no brand band at the foot of the preview: $band")
            assertEquals(ShareCardColors.Page, page, "no white card page in the preview")
            onNodeWithText(GuideShareImageStrings.shareAsText).assertDoesNotExist()

            onNodeWithText(GuideShareImageStrings.shareImage).performClick()
            waitUntil(timeoutMillis = 5_000) { images.shared.isNotEmpty() }
            waitForIdle()

            val (png, caption) = images.shared.single()
            assertEquals(1080, GuideShareImageContract.pngSize(png).first)
            assertEquals("caption", caption)
            assertEquals(1, dismissed, "the sheet closes once the image is handed over")
        }
}
