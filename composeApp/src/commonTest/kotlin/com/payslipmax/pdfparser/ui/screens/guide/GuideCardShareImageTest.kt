package com.payslipmax.pdfparser.ui.screens.guide

import com.payslipmax.pdfparser.guide.GuideLoadResult
import com.payslipmax.pdfparser.guide.data.GuideBundleParser
import com.payslipmax.pdfparser.guide.domain.GuideIndex
import com.payslipmax.pdfparser.guide.domain.GuideProfile
import com.payslipmax.pdfparser.guide.domain.GuideShareImage
import com.payslipmax.pdfparser.guide.domain.GuideShareTrust
import com.payslipmax.pdfparser.guide.model.GuideBasis
import com.payslipmax.pdfparser.subscription.StoreListing
import com.payslipmax.pdfparser.testing.SyntheticGuideBundle
import com.payslipmax.pdfparser.testing.SyntheticGuideRuleChange
import com.payslipmax.pdfparser.ui.theme.GuideMaintenanceStrings
import com.payslipmax.pdfparser.ui.theme.GuideShareImageStrings
import com.payslipmax.pdfparser.ui.theme.GuideStrings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GuideCardShareImageTest {
    private val index = GuideIndex((GuideBundleParser.parse(SyntheticGuideBundle.JSON) as GuideLoadResult.Loaded).bundle)

    private fun card(
        id: String,
        unlocked: Boolean = true,
        guide: GuideIndex = index,
        profile: GuideProfile? = null,
    ) = checkNotNull(guide.cardContent(id, unlocked, nowMillis = 0L, profile))

    @Test
    fun anUnlockedCardGivesTheFullImageWithItsAuthorityAndSections() {
        val image = assertIs<GuideShareImage.Full>(card("RB-T5").shareImage())

        assertEquals("Rule 114 TR", image.cite)
        assertEquals(listOf("A short key point for RB-T5"), image.key)
        assertEquals(listOf("A form"), image.attach)
        assertEquals("Synthetic card RB-T5?", image.title)
        assertEquals("2026-10-07", image.rulesAsOf)
    }

    @Test
    fun aLockedCardGivesTheLiteImageAndNoneOfThePaidHalf() {
        // why: owner decision D1. A free user's forward must not carry the Premium authority, key points or attach list.
        val image = assertIs<GuideShareImage.Lite>(card("RB-T5", unlocked = false).shareImage())
        val text = image.toString()

        listOf("Rule 114 TR", "A short key point", "A form", "Longer details").forEach { assertFalse(text.contains(it), it) }
    }

    @Test
    fun theDetailsTextAndTheOfficersOwnFigureNeverReachAnImage() {
        // why: the "your figure" line is computed from the officer's payslip; it must never leave the device in a share.
        val profile = GuideProfile(2026, 6, level = "14", basicPay = 144200.0, daPercent = 60, tptaClass = null, hraAmount = null)
        val personal = card(SyntheticGuideBundle.PERSONAL_CARD, guide = GuideIndex(SyntheticGuideBundle.withFigures()), profile = profile)
        val figure = assertNotNull(personal.full?.figure, "the fixture must resolve a figure, or this test proves nothing")
        val text = personal.shareImage().toString()

        assertFalse(text.contains(figure.toString()))
        assertFalse(text.contains("FoodRate"))
        assertFalse(text.contains("Longer details"))
    }

    @Test
    fun theTdSummaryCardHasNoImage() {
        // why: owner decision D4. The TD table card keeps its current share; it is free and carries the officer's own row.
        assertNull(card(SyntheticGuideBundle.TD_SUMMARY_CARD, guide = GuideIndex(SyntheticGuideBundle.withTdSummary())).shareImage())
    }

    @Test
    fun everyWarningOnTheCardReachesTheImage() {
        assertTrue(card(SyntheticGuideBundle.UNVERIFIED_CARD).shareImage()!!.trust.unverified)
        assertEquals(GuideBasis.OPEN_SOURCE, card(SyntheticGuideBundle.OPEN_SOURCE_CARD).shareImage()!!.trust.basis)
        assertTrue(card(SyntheticGuideBundle.NO_CITE_CARD).shareImage()!!.trust.noOfficialSource)
        assertTrue(card(SyntheticGuideBundle.AMENDED_CARD, unlocked = false).shareImage()!!.trust.amended)
        val changed = GuideIndex(SyntheticGuideRuleChange.bundle())
        assertEquals("2026-11-15", card(SyntheticGuideRuleChange.OLD_CARD, guide = changed).shareImage()!!.trust.replacedOn)
    }

    @Test
    fun theFullCaptionIsTitleAuthorityAndBothStoreLinks() {
        val expected =
            "Synthetic card RB-T5?\n\nAuthority: Rule 114 TR\n\nGet PayslipMax, Payslip & Part II Manager:\n" +
                "Android: ${StoreListing.PLAY_URL}\niPhone: ${StoreListing.APP_STORE_URL}"

        assertEquals(expected, card("RB-T5").shareImage()!!.caption())
    }

    @Test
    fun theCaptionWordsItsWarningsAsTheClaimNoteDoes() {
        // why: one wording per warning across the note and the caption (SSOT); the unverified line wins over the basis line, as in the note.
        assertTrue(card(SyntheticGuideBundle.UNVERIFIED_CARD).shareImage()!!.caption().contains("\n${GuideStrings.shareUnverified}\n"))
        assertTrue(card(SyntheticGuideBundle.OPEN_SOURCE_CARD).shareImage()!!.caption().contains("\n${GuideStrings.shareOpenSource}\n"))
        val changed = GuideIndex(SyntheticGuideRuleChange.bundle())
        val replaced = card(SyntheticGuideRuleChange.OLD_CARD, guide = changed).shareImage()!!.caption()
        assertTrue(replaced.contains("\nReplaced on 15 Nov 2026. It applies only to claims for earlier periods.\n"))
    }

    @Test
    fun anUnverifiedBasisCardCarriesOnlyTheUnverifiedWarning() {
        // why: as in the claim note, the stronger warning replaces the basis line; two stacked warnings would read as two problems.
        val trust = GuideShareTrust(null, amended = false, unverified = true, noOfficialSource = false, replacedOn = null, basis = GuideBasis.OPEN_SOURCE)
        val caption = GuideShareImage.Lite("How much", "Title?", "Answer.", trust, "2026-10-07").caption()

        assertTrue(caption.contains(GuideStrings.shareUnverified))
        assertFalse(caption.contains(GuideStrings.shareOpenSource))
    }

    @Test
    fun theLiteCaptionHasNoAuthority() {
        assertFalse(card("RB-T5", unlocked = false).shareImage()!!.caption().contains("Rule 114 TR"))
    }

    private fun trust(
        ratesAsOf: String? = null,
        amended: Boolean = false,
        unverified: Boolean = false,
        noOfficialSource: Boolean = false,
        replacedOn: String? = null,
        basis: GuideBasis? = null,
    ) = GuideShareTrust(ratesAsOf, amended, unverified, noOfficialSource, replacedOn, basis)

    @Test
    fun theImageChipsUseTheCardScreensLabelsInItsOrder() {
        // why: a chip must read the same on the forward as on the card screen (SSOT), and warnings must look like warnings.
        val all = trust("2026-01", amended = true, unverified = true, noOfficialSource = true, replacedOn = "2026-11-15", basis = GuideBasis.DOPT_OM)

        assertEquals(
            listOf(
                ShareChip(GuideMaintenanceStrings.chipReplacedOn("2026-11-15"), ShareChipTone.WARNING),
                ShareChip(GuideStrings.chipRatesAsOf("2026-01"), ShareChipTone.INFO),
                ShareChip(GuideStrings.chipAmended, ShareChipTone.CHANGE),
                ShareChip(GuideStrings.chipUnverified, ShareChipTone.WARNING),
                ShareChip(GuideStrings.chipDoptOm, ShareChipTone.WARNING),
                ShareChip(GuideStrings.chipNoOfficialSource, ShareChipTone.INFO),
            ),
            all.imageChips(),
        )
        assertEquals(listOf(ShareChip(GuideStrings.chipOpenSourceInfo, ShareChipTone.WARNING)), trust(basis = GuideBasis.OPEN_SOURCE).imageChips())
        assertTrue(trust().imageChips().isEmpty())
    }

    @Test
    fun theImageWarningBoxUsesTheCardScreensNoticesUnderTheClaimNotesRule() {
        // why: the box speaks in the card screen's words, and like the note and caption the unverified line replaces the basis line.
        val replaced = "Replaced on 15 Nov 2026. It applies only to claims for earlier periods."

        assertEquals(listOf(replaced, GuideStrings.unverifiedWarning), trust(unverified = true, replacedOn = "2026-11-15", basis = GuideBasis.OPEN_SOURCE).imageWarnings())
        assertEquals(listOf(GuideStrings.openSourceWarning), trust(basis = GuideBasis.OPEN_SOURCE).imageWarnings())
        assertEquals(listOf(GuideStrings.doptOmWarning), trust(basis = GuideBasis.DOPT_OM).imageWarnings())
        assertTrue(trust(ratesAsOf = "2026-01", amended = true, noOfficialSource = true).imageWarnings().isEmpty())
    }

    @Test
    fun theFooterDatesTheRulesSoAnOldForwardShowsItsAge() {
        // why: owner decision D9. A forward seen months later must say how old its rules are; no date never prints "Rules as of".
        assertEquals("Rules as of 10 Nov 2026 · ${GuideShareImageStrings.disclaimer}", GuideShareImageStrings.footer("2026-11-10"))
        assertEquals(GuideShareImageStrings.disclaimer, GuideShareImageStrings.footer(""))
    }
}
