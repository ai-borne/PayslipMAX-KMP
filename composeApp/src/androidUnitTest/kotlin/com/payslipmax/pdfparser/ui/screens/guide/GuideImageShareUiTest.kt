package com.payslipmax.pdfparser.ui.screens.guide

import android.app.Dialog
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.payslipmax.pdfparser.guide.GuideShareImageContract
import com.payslipmax.pdfparser.guide.domain.GuideShareImage
import com.payslipmax.pdfparser.testing.FakeCardImageShare
import com.payslipmax.pdfparser.testing.FakeCrashReporter
import com.payslipmax.pdfparser.testing.FakeGuideRepository
import com.payslipmax.pdfparser.ui.theme.GuideMaintenanceStrings
import com.payslipmax.pdfparser.ui.theme.GuideShareImageStrings
import com.payslipmax.pdfparser.ui.theme.GuideStrings
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Plan 25, Phase 5: Share on the opened card. With the flag off nothing changes (the unlocked card sends the claim note at once, a
 * locked card has no Share). With it on, Share opens the preview sheet: a locked card offers the lite image alone, an unlocked one the
 * full image with the claim note below it; Back closes the sheet and leaves the card. Robolectric never draws a frame by itself, so
 * [drawSheet] draws the sheet's window once, as a phone does every frame; the PNG then comes from the production capture.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h2400dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GuideImageShareUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val dispatcher = StandardTestDispatcher()
    private val guide = GuideViewModel(FakeGuideRepository(), FakeCrashReporter(), dispatcher)
    private val images = FakeCardImageShare()
    private val notes = mutableListOf<String>()
    private val platform = GuidePlatform(copy = {}, share = { text, _ -> notes += text }, shareImage = images::share)
    private var backs = 0

    private fun show(
        unlocked: Boolean,
        enabled: Boolean,
    ) {
        guide.openCard("RB-T5")
        composeRule.setContent {
            GuideCardHost(GuideAccess(unlocked, onUnlock = {}), onBack = { backs++ }, viewModel = guide, platform = platform, imageShareEnabled = enabled)
        }
        settle()
    }

    private fun settle() {
        dispatcher.scheduler.advanceUntilIdle()
        composeRule.waitForIdle()
    }

    private fun tap(text: String) {
        composeRule.onNodeWithText(text).performClick()
        settle()
    }

    private fun showing(text: String) = composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun sheet(): Dialog = checkNotNull(ShadowDialog.getLatestDialog()) { "no sheet is open" }

    private fun drawSheet(): Bitmap {
        lateinit var frame: Bitmap
        composeRule.runOnUiThread {
            val root = sheet().window!!.decorView
            frame = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(frame))
        }
        composeRule.waitForIdle()
        return frame
    }

    private fun shareImageAndWait() {
        drawSheet()
        tap(GuideShareImageStrings.shareImage)
        composeRule.waitUntil(5_000) { images.shared.isNotEmpty() }
        settle()
    }

    @Test
    fun flagOffTheUnlockedShareStillSendsTheClaimNoteAtOnce() {
        // why: the kill switch off must be the E8 behaviour byte for byte; no sheet, no image.
        show(unlocked = true, enabled = false)

        tap(GuideStrings.share)

        assertEquals(1, notes.size)
        assertTrue(notes.single().startsWith("${GuideStrings.shareHeader}\n\nSynthetic card RB-T5?"))
        assertTrue(!showing(GuideShareImageStrings.shareImage) && images.shared.isEmpty())
    }

    @Test
    fun flagOffALockedCardStillHasNoShare() {
        show(unlocked = false, enabled = false)

        composeRule.onNodeWithText(GuideStrings.share).assertDoesNotExist()
    }

    @Test
    fun theShippedGuideTabOpensThePreviewFromTheCardsShare() {
        // why: D11, Phase 6. The tab is built with the flag's own default (no override), so this is what a release shows: Share on an
        // opened card opens the preview with both buttons and sends nothing by itself.
        composeRule.setContent {
            GuideTab(GuideNavState(), GuideAccess(true, onUnlock = {}), guide, GuideSearchViewModel(guide, dispatcher), platform = platform)
        }
        settle()
        for (step in listOf("Travel", "Daily allowance on duty", "Synthetic card RB-T5?", GuideStrings.share)) tap(step)

        composeRule.onNodeWithText(GuideShareImageStrings.shareImage).assertIsDisplayed()
        composeRule.onNodeWithText(GuideShareImageStrings.shareAsText).assertIsDisplayed()
        assertTrue(notes.isEmpty() && images.shared.isEmpty())
    }

    @Test
    fun flagOnALockedCardSharesTheLiteImageOnlyAndGainsNoPremiumControl() {
        // why: D1 and D2. A free user may forward the title and answer (the hook), never the paid half or the Premium claim note.
        show(unlocked = false, enabled = true)
        for (premium in listOf(GuideStrings.pin, GuideStrings.copyCite, GuideMaintenanceStrings.suggest)) {
            composeRule.onNodeWithText(premium).assertDoesNotExist()
        }
        assertTrue(images.shared.isEmpty() && notes.isEmpty(), "nothing leaves before a tap")

        tap(GuideStrings.share)
        composeRule.onNodeWithText(GuideShareImageStrings.shareImage).assertIsDisplayed()
        composeRule.onNodeWithText(GuideShareImageStrings.shareAsText).assertDoesNotExist()
        shareImageAndWait()

        val (png, caption) = images.shared.single()
        assertEquals(1080, GuideShareImageContract.pngSize(png).first)
        val lite = checkNotNull(guide.card("RB-T5", false, null)?.shareImage())
        assertTrue(lite is GuideShareImage.Lite)
        assertEquals(lite.caption(), caption)
        assertTrue(!caption.contains("Rule 114 TR"), "the lite caption carries no authority")
        assertTrue(notes.isEmpty())
        // The sheet dismisses asynchronously after the hand-over, so wait for it instead of sampling once (CI flake, release variant).
        composeRule.waitUntil(5_000) { !showing(GuideShareImageStrings.shareImage) }
        assertTrue(!showing(GuideShareImageStrings.shareImage), "the sheet closes once the image is handed over")
    }

    @Test
    fun flagOnAnUnlockedCardOffersBothAndShareAsTextSendsTheClaimNote() {
        show(unlocked = true, enabled = true)

        tap(GuideStrings.share)
        assertTrue(notes.isEmpty(), "Share opens the preview; it sends nothing by itself")
        composeRule.onNodeWithText(GuideShareImageStrings.shareImage).assertIsDisplayed()
        tap(GuideShareImageStrings.shareAsText)

        assertEquals(1, notes.size)
        assertTrue(notes.single().contains("Authority: Rule 114 TR"))
        assertTrue(images.shared.isEmpty())
        assertTrue(!showing(GuideShareImageStrings.shareAsText), "the sheet closes once the note is handed over")
    }

    @Test
    fun flagOnAnUnlockedCardSharesTheFullImageWithItsAuthorityInTheCaption() {
        show(unlocked = true, enabled = true)

        tap(GuideStrings.share)
        shareImageAndWait()

        val (png, caption) = images.shared.single()
        assertEquals(1080, GuideShareImageContract.pngSize(png).first)
        assertTrue(caption.startsWith("Synthetic card RB-T5?\n\nAuthority: Rule 114 TR"))
    }

    @Test
    fun thePreviewDrawsTheRecordedCardItself() {
        // why: D2, "the preview is the image that will be sent". The sheet draws the capture's own layer, so the dark brand band sits at
        // the foot of the preview and the white card page above it; a preview that drew nothing (or something else) fails here.
        show(unlocked = true, enabled = true)
        tap(GuideStrings.share)
        drawSheet()
        val frame = drawSheet()

        val box = composeRule.onNodeWithContentDescription(GuideShareImageStrings.previewDescription).fetchSemanticsNode().boundsInWindow
        val midX = box.center.x.toInt()
        val band = frame.getPixel(midX, (box.bottom - box.height * 0.015f).toInt())
        val page = frame.getPixel(box.left.toInt() + 4, (box.top + box.height * 0.3f).toInt())

        assertTrue(listOf(Color.red(band), Color.green(band), Color.blue(band)).all { it < 0x20 }, "no brand band at the foot: #${Integer.toHexString(band)}")
        assertEquals(Color.WHITE, page, "no white card page in the preview")
    }

    @Test
    fun aFailedShareSaysSoAndKeepsTheSheetOpen() {
        // why: the officer must know the image did not go, and be able to try again or send the text instead.
        images.fails = true
        show(unlocked = true, enabled = true)

        tap(GuideStrings.share)
        drawSheet()
        tap(GuideShareImageStrings.shareImage)
        composeRule.waitUntil(5_000) { showing(GuideShareImageStrings.shareFailed) }

        assertTrue(showing(GuideShareImageStrings.shareImage) && images.shared.isEmpty())
    }

    @Test
    fun backClosesTheSheetAndLeavesTheCard() {
        // why: Back on the sheet is "not now", never "leave the card" (navigation plan: the sheet is local, unsaved state).
        show(unlocked = true, enabled = true)
        tap(GuideStrings.share)

        composeRule.runOnUiThread { (sheet() as ComponentDialog).onBackPressedDispatcher.onBackPressed() }
        settle()

        assertTrue(!showing(GuideShareImageStrings.shareImage), "Back must close the sheet")
        composeRule.onNodeWithText("Synthetic card RB-T5?").assertIsDisplayed()
        assertEquals(0, backs)
        assertTrue(images.shared.isEmpty() && notes.isEmpty())
    }
}
