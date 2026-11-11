package com.payslipmax.pdfparser.ui.screens.friendoffer

import com.payslipmax.pdfparser.ui.platform.FriendOfferStore
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Why: never show a share button that would share something broken, and keep it dark until the flag is flipped. */
class FriendOfferAvailabilityTest {
    @Test
    fun offWhenFlagIsFalseEvenWithValidConfig() {
        FriendOfferStore.entries.forEach {
            assertFalse(isFriendOfferEnabled(flag = false, store = it, config = FriendOfferConfig.DEFAULT))
        }
    }

    @Test
    fun onWhenFlagIsTrueAndConfigIsValid() {
        FriendOfferStore.entries.forEach {
            assertTrue(isFriendOfferEnabled(flag = true, store = it, config = FriendOfferConfig.DEFAULT))
        }
    }

    @Test
    fun offWhenLinkOrCodeIsInvalidEvenIfFlagIsTrue() {
        val badLink = FriendOfferConfig.DEFAULT.copy(playListingUrl = "http://play.google.com/x")
        val badCode = FriendOfferConfig.DEFAULT.copy(code = "")
        assertFalse(isFriendOfferEnabled(flag = true, store = FriendOfferStore.PLAY, config = badLink))
        assertFalse(isFriendOfferEnabled(flag = true, store = FriendOfferStore.APP_STORE, config = badCode))
    }

    @Test
    fun otherStoresBrokenLinkDoesNotDisableThisStore() {
        val badApple = FriendOfferConfig.DEFAULT.copy(appStoreRedeemUrl = "")
        assertTrue(isFriendOfferEnabled(flag = true, store = FriendOfferStore.PLAY, config = badApple))
    }
}
