package com.payslipmax.pdfparser.ui.screens.friendoffer

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The link inside the shared message must be findable in the preview: [FriendOfferLinks.urlRanges] says which characters to style. */
class FriendOfferLinkTest {
    @Test
    fun findsTheStoreLinkAndStopsAtLineEnd() {
        val message = "Get it: https://play.google.com/store/apps/details?id=in.aiborne.payslipmax\nCode: X"
        val ranges = FriendOfferLinks.urlRanges(message)
        assertEquals(1, ranges.size)
        assertEquals("https://play.google.com/store/apps/details?id=in.aiborne.payslipmax", message.substring(ranges[0]))
    }

    @Test
    fun findsTheRedeemLinkWithItsQuery() {
        val message = "Get 3 months free: https://apps.apple.com/redeem?ctx=offercodes&id=1&code=A"
        assertEquals("https://apps.apple.com/redeem?ctx=offercodes&id=1&code=A", message.substring(FriendOfferLinks.urlRanges(message).single()))
    }

    @Test
    fun textWithoutALinkHasNoRanges() {
        assertTrue(FriendOfferLinks.urlRanges("no link here").isEmpty())
    }

    @Test
    fun previewOffersLineBreaksAfterQueryMarksOnlyAndKeepsTheSharedTextIntact() {
        val message = "Hi? https://apps.apple.com/redeem?ctx=a&id=1&code=A"
        val preview = FriendOfferLinks.previewText(message)
        assertTrue(preview.contains("redeem?\u200Bctx=a&\u200Bid=1&\u200Bcode=A"))
        assertTrue(preview.startsWith("Hi? https"), "text outside the link is untouched")
        assertEquals(message, preview.replace("\u200B", ""), "stripping the break hints gives back the shared text")
    }
}
