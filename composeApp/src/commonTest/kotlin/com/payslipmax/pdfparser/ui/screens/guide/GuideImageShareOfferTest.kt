package com.payslipmax.pdfparser.ui.screens.guide

import com.payslipmax.pdfparser.guide.GuideLoadResult
import com.payslipmax.pdfparser.guide.data.GuideBundleParser
import com.payslipmax.pdfparser.guide.domain.GuideIndex
import com.payslipmax.pdfparser.guide.domain.GuideShareImage
import com.payslipmax.pdfparser.subscription.LaunchFlags
import com.payslipmax.pdfparser.testing.FakeCardImageShare
import com.payslipmax.pdfparser.testing.SyntheticGuideBundle
import com.payslipmax.pdfparser.ui.theme.GuideStrings
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Plan 25, Phase 5: what Share offers on a card. The flag decides whether the image exists at all (off = today exactly); the
 * entitlement decides which image (D1) and whether the claim note sits beside it (D2: Premium only); the TD summary keeps its own (D4).
 */
class GuideImageShareOfferTest {
    private val index = GuideIndex((GuideBundleParser.parse(SyntheticGuideBundle.JSON) as GuideLoadResult.Loaded).bundle)
    private val notes = mutableListOf<Pair<String, String>>()
    private val images = FakeCardImageShare()
    private val platform = GuidePlatform(copy = {}, share = { text, title -> notes += text to title }, shareImage = images::share)

    private fun card(
        id: String = "RB-T5",
        unlocked: Boolean = true,
        guide: GuideIndex = index,
    ) = checkNotNull(guide.cardContent(id, unlocked, nowMillis = 0L, profile = null))

    @Test
    fun theImageShareShipsOnFromPhase6() {
        // why: D11. Built off, flipped in Phase 6's own commit once Phase F closed and the Pixel walk passed; off again is the kill switch.
        assertTrue(LaunchFlags.GUIDE_IMAGE_SHARE_ENABLED, "turning the image share off is a kill-switch decision: change this test with it")
        assertFalse(isGuideImageShareEnabled(guideEnabled = true, imageShareEnabled = false))
        assertFalse(isGuideImageShareEnabled(guideEnabled = false, imageShareEnabled = true), "the image share lives in the Guide")
        assertTrue(isGuideImageShareEnabled(guideEnabled = true, imageShareEnabled = true))
    }

    @Test
    fun withTheFlagOffNoCardOffersAnImage() {
        // why: flag off must be today's behaviour exactly: the unlocked card's Share sends the note, a locked card has no Share.
        assertNull(card().imageShareOffer(platform, enabled = false))
        assertNull(card(unlocked = false).imageShareOffer(platform, enabled = false))
    }

    @Test
    fun aLockedCardOffersTheLiteImageAndNoClaimNote() {
        // why: D1 and D2. A free user can spread the card, but neither the paid half nor the Premium claim note can leave with it.
        val offer = assertNotNull(card(unlocked = false).imageShareOffer(platform, enabled = true))

        assertIs<GuideShareImage.Lite>(offer.image)
        assertNull(offer.sendNote, "Share as text is Premium only")
        assertFalse(offer.caption.contains("Rule 114 TR"), "the lite caption carries no authority (P4)")
    }

    @Test
    fun anUnlockedCardOffersTheFullImageAndTheClaimNoteBesideIt() {
        val unlocked = card()
        val offer = assertNotNull(unlocked.imageShareOffer(platform, enabled = true))

        assertIs<GuideShareImage.Full>(offer.image)
        assertEquals(offer.image.caption(), offer.caption)
        assertTrue(notes.isEmpty(), "building the offer shares nothing")
        assertNotNull(offer.sendNote).invoke()
        assertEquals(listOf(unlocked.shareNote()!! to GuideStrings.shareChooserTitle), notes, "Share as text is today's claim note, unchanged")
    }

    @Test
    fun theTdSummaryCardKeepsItsOwnShare() {
        // why: D4. Only the rule cards get an image; the TD table card keeps today's share.
        val td = card(SyntheticGuideBundle.TD_SUMMARY_CARD, guide = GuideIndex(SyntheticGuideBundle.withTdSummary()))

        assertNull(td.imageShareOffer(platform, enabled = true))
    }

    @Test
    fun sendingHandsThePngAndCaptionToTheSeamOnceAndThenZeroesTheBytes() {
        // why: the PNG is the card in memory; the caller forgets it as soon as the sheet has it, as the order page share does.
        val offer = assertNotNull(card().imageShareOffer(platform, enabled = true))
        val png = byteArrayOf(-119, 80, 78, 71, 1, 2, 3)

        assertTrue(offer.send(png))

        assertEquals(1, images.shared.size)
        assertContentEquals(byteArrayOf(-119, 80, 78, 71, 1, 2, 3), images.shared.single().first)
        assertEquals(offer.caption, images.shared.single().second)
        assertTrue(png.all { it == 0.toByte() }, "the PNG must be zeroed after the share")
    }

    @Test
    fun aFailedShareSaysSoAndStillZeroesTheBytes() {
        images.fails = true
        val offer = assertNotNull(card().imageShareOffer(platform, enabled = true))
        val png = byteArrayOf(1, 2, 3)

        assertFalse(offer.send(png))

        assertTrue(png.all { it == 0.toByte() })
    }
}
