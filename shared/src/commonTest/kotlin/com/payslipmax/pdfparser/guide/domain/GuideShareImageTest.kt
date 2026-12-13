package com.payslipmax.pdfparser.guide.domain

import com.payslipmax.pdfparser.guide.model.GuideBasis
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GuideShareImageTest {
    private val trust =
        GuideShareTrust(
            ratesAsOf = "2026-01",
            amended = true,
            unverified = true,
            noOfficialSource = false,
            replacedOn = "2026-11-15",
            basis = GuideBasis.OPEN_SOURCE,
        )

    private fun full(
        key: List<String> = listOf("k1", "k2", "k3", "k4", "k5"),
        attach: List<String> = listOf("a1"),
        watch: List<String> = listOf("w1", "w2"),
    ) = GuideShareImage.Full(
        facetLabel = "How much",
        title = "Food charges on TD?",
        answer = "A fixed daily amount.",
        trust = trust,
        rulesAsOf = "2026-11-10",
        cite = "MoD letter 1/2/3",
        key = key,
        attach = attach,
        watch = watch,
    )

    @Test
    fun anUncutImageShowsEverySectionAndIsNotMarkedCut() {
        val image = full()

        assertEquals(listOf("k1", "k2", "k3", "k4", "k5"), image.shownKey)
        assertEquals(listOf("a1"), image.shownAttach)
        assertEquals(listOf("w1", "w2"), image.shownWatch)
        assertFalse(image.isCut)
    }

    @Test
    fun eachCutLevelDropsTheNextSectionInTheOwnersOrder() {
        // why: owner decision D5. Watch out goes first, then Attach, then key points after the third; the answer to "what is
        // the authority" (the cite) and the first key points are what an officer forwards the card for.
        val one = full().cut(1)
        assertEquals(emptyList(), one.shownWatch)
        assertEquals(listOf("a1"), one.shownAttach)
        assertEquals(5, one.shownKey.size)

        val two = full().cut(2)
        assertEquals(emptyList(), two.shownWatch)
        assertEquals(emptyList(), two.shownAttach)
        assertEquals(5, two.shownKey.size)

        val three = full().cut(3)
        assertEquals(listOf("k1", "k2", "k3"), three.shownKey)
        assertTrue(three.isCut)
    }

    @Test
    fun noCutLevelEverTouchesTheAuthorityTheAnswerOrTheTrustState() {
        // why: decision P1. A forwarded image has no app around it, so the warnings and the cite must survive every cut.
        for (level in 0..GuideShareImage.Full.MAX_CUT_LEVEL) {
            val cut = full().cut(level)
            assertEquals("MoD letter 1/2/3", cut.cite, "level $level")
            assertEquals("Food charges on TD?", cut.title, "level $level")
            assertEquals("A fixed daily amount.", cut.answer, "level $level")
            assertEquals(trust, cut.trust, "level $level")
            assertEquals("2026-11-10", cut.rulesAsOf, "level $level")
        }
    }

    @Test
    fun aLevelOutsideTheRangeIsClampedSoTheLastLevelIsAlwaysReachable() {
        assertEquals(GuideShareImage.Full.MAX_CUT_LEVEL, full().cut(99).cutLevel)
        assertEquals(0, full().cut(-1).cutLevel)
    }

    @Test
    fun anImageIsMarkedCutOnlyWhenSomethingWasActuallyHidden() {
        // why: the "Full checklist in PayslipMax" line must not appear on an image that lost nothing.
        assertFalse(full(watch = emptyList()).cut(1).isCut)
        assertTrue(full().cut(1).isCut)
        assertFalse(full(key = listOf("k1", "k2", "k3"), attach = emptyList(), watch = emptyList()).cut(3).isCut)
    }

    @Test
    fun theShareTrustKeepsEveryWarningButNotTheRecentlyUpdatedFlag() {
        // why: "updated" comes from the change log, which never reaches a share; every other flag is a warning the reader needs.
        val source =
            GuideTrust(
                ratesAsOf = "2026-01",
                amended = true,
                unverified = true,
                noOfficialSource = true,
                updated = true,
                replacedUntil = "2026-11-15",
                basis = GuideBasis.DOPT_OM,
            )

        assertEquals(
            GuideShareTrust("2026-01", amended = true, unverified = true, noOfficialSource = true, replacedOn = "2026-11-15", basis = GuideBasis.DOPT_OM),
            GuideShareTrust.of(source),
        )
    }

    @Test
    fun aLiteImageHoldsThePublicHalfAndItsWarnings() {
        val lite = GuideShareImage.Lite("How much", "Food charges on TD?", "A fixed daily amount.", trust, "2026-11-10")

        assertEquals(trust, lite.trust)
        assertEquals("Food charges on TD?", lite.title)
    }
}
