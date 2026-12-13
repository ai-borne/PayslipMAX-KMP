package com.payslipmax.pdfparser.guide.domain

import com.payslipmax.pdfparser.subscription.StoreListing
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GuideShareCaptionTest {
    private val labels =
        GuideShareCaptionLabels(
            authority = "Authority:",
            getApp = "Get PayslipMax:",
            android = "Android:",
            iphone = "iPhone:",
        )

    private val trust = GuideShareTrust(null, amended = false, unverified = false, noOfficialSource = false, replacedOn = null, basis = null)

    private fun full(cite: String = "MoD letter 1/2/3") =
        GuideShareImage.Full("How much", "Food charges on TD?", "A fixed daily amount.", trust, "2026-11-10", cite, listOf("k1"), emptyList(), emptyList())

    private val links = "Get PayslipMax:\nAndroid: ${StoreListing.PLAY_URL}\niPhone: ${StoreListing.APP_STORE_URL}"

    @Test
    fun aFullCaptionIsExactlyTitleAuthorityAndTheStoreLinks() {
        val expected = "Food charges on TD?\n\nAuthority: MoD letter 1/2/3\n\n$links"

        assertEquals(expected, GuideShareCaption.build(full(), warnings = emptyList(), labels))
    }

    @Test
    fun warningLinesSitBetweenTheAuthorityAndTheLinks() {
        // why: the caption can be copied without the image; an unverified authority must not travel without its warning.
        val caption = GuideShareCaption.build(full(), warnings = listOf("Replaced on 15 Nov 2026.", "Unverified point."), labels)

        assertEquals("Food charges on TD?\n\nAuthority: MoD letter 1/2/3\n\nReplaced on 15 Nov 2026.\nUnverified point.\n\n$links", caption)
    }

    @Test
    fun aLiteCaptionCarriesNoAuthorityButKeepsItsWarnings() {
        // why: owner decision D1 keeps the authority Premium, in the caption as on the image.
        val lite = GuideShareImage.Lite("How much", "Food charges on TD?", "A fixed daily amount.", trust, "2026-11-10")

        assertEquals("Food charges on TD?\n\n$links", GuideShareCaption.build(lite, warnings = emptyList(), labels))
        assertEquals("Food charges on TD?\n\nUnverified point.\n\n$links", GuideShareCaption.build(lite, listOf("Unverified point."), labels))
    }

    @Test
    fun aCardWithNoCiteHasNoAuthorityLine() {
        val caption = GuideShareCaption.build(full(cite = " "), warnings = emptyList(), labels)

        assertFalse(caption.contains("Authority:"))
        assertTrue(caption.startsWith("Food charges on TD?\n\nGet PayslipMax:"))
    }
}
