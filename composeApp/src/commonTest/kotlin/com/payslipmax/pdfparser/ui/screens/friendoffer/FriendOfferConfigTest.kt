package com.payslipmax.pdfparser.ui.screens.friendoffer

import com.payslipmax.pdfparser.ui.platform.FriendOfferStore
import com.payslipmax.pdfparser.ui.theme.AppStringsFriendOffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Why: a typo or junk in the shipped links or code would share something broken or unsafe, and "N months" must never drift from the config. */
class FriendOfferConfigTest {
    private val config = FriendOfferConfig.DEFAULT

    @Test
    fun shippedConfigIsValidForBothStores() {
        FriendOfferStore.entries.forEach { assertTrue(config.isValid(it), "invalid for $it") }
    }

    @Test
    fun listingLinksAreHttpsOnTheirOwnStoreHost() {
        assertTrue(config.listingUrl(FriendOfferStore.PLAY).startsWith("https://play.google.com/"))
        assertTrue(config.listingUrl(FriendOfferStore.APP_STORE).startsWith("https://apps.apple.com/"))
    }

    @Test
    fun playListingTargetsTheRealApplicationId() {
        assertEquals(
            "https://play.google.com/store/apps/details?id=in.aiborne.payslipmax",
            config.listingUrl(FriendOfferStore.PLAY),
        )
    }

    @Test
    fun onlyAppleHasARedeemLinkAndItCarriesTheCode() {
        assertNull(config.redeemUrl(FriendOfferStore.PLAY))
        assertEquals(
            "https://apps.apple.com/redeem?ctx=offercodes&id=6809181013&code=PAYSLIPMAX3",
            config.redeemUrl(FriendOfferStore.APP_STORE),
        )
    }

    @Test
    fun codeIsNonBlankAsciiLettersAndDigits() {
        assertTrue(config.code.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' })
    }

    /**
     * Why: Play locks a custom code once created and never frees it, and PAYSLIPMAX3 was burned by a first attempt, so the live Play promotion
     * is FRIENDMAX3 while Apple's offer code stays PAYSLIPMAX3. The share message must carry the code the store will accept.
     */
    @Test
    fun eachStoreCarriesItsOwnLiveCode() {
        assertEquals("FRIENDMAX3", config.code)
        assertEquals("FRIENDMAX3", FriendOfferConfig.PLAY_OFFER_CODE)
        assertEquals("PAYSLIPMAX3", FriendOfferConfig.APP_STORE_OFFER_CODE)
    }

    @Test
    fun rejectsBadCodes() {
        listOf("", " ", "PAY SLIP", "PAY\nSLIP", "PAY-3", "PAYSLÏP").forEach {
            assertFalse(config.copy(code = it).isValid(FriendOfferStore.PLAY), "accepted '$it'")
        }
    }

    @Test
    fun rejectsBadLinks() {
        listOf(
            "http://play.google.com/store/apps/details?id=x",
            "https://evil.example/store/apps/details?id=x",
            "https://play.google.com.evil.example/x",
            "https://play.google.com/x y",
            "https://play.google.com/x\u0007",
            "",
        ).forEach {
            assertFalse(config.copy(playListingUrl = it).isValid(FriendOfferStore.PLAY), "accepted '$it'")
        }
        assertFalse(config.copy(appStoreRedeemUrl = "https://apps.apple.com/x\ty").isValid(FriendOfferStore.APP_STORE))
        assertFalse(config.copy(appStoreRedeemUrl = "").isValid(FriendOfferStore.APP_STORE))
    }

    @Test
    fun offerLengthIsPositiveAndTheCopyContainsIt() {
        assertTrue(config.months > 0)
        assertFalse(config.copy(months = 0).isValid(FriendOfferStore.PLAY))
        assertTrue(AppStringsFriendOffer.messageTemplate(config.months).contains(config.months.toString()))
        assertTrue(AppStringsFriendOffer.offerLength(7).contains("7"))
    }

    @Test
    fun renewalWordingDiffersPerStore() {
        val play = AppStringsFriendOffer.renewalLine(FriendOfferStore.PLAY, config)
        val apple = AppStringsFriendOffer.renewalLine(FriendOfferStore.APP_STORE, config)
        assertTrue(play.contains("renews at ₹999/yr unless you cancel"))
        assertFalse(apple.contains("renew", ignoreCase = true), "Apple offer does not auto-renew")
    }
}
