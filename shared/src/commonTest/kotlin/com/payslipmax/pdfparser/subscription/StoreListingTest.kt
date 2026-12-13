package com.payslipmax.pdfparser.subscription

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * why: these two links are printed into every shared rule card's caption and every Friend Offer message. A typo sends every
 * officer who receives a forward to a dead page, and no test of either feature would notice on its own, so the exact values are
 * pinned here, at their one source.
 */
class StoreListingTest {
    @Test
    fun thePlayLinkOpensThePublishedApplicationId() {
        assertEquals("https://play.google.com/store/apps/details?id=in.aiborne.payslipmax", StoreListing.PLAY_URL)
    }

    @Test
    fun theAppStoreLinkOpensThePublishedAppleId() {
        assertEquals("https://apps.apple.com/app/id6809181013", StoreListing.APP_STORE_URL)
    }
}
