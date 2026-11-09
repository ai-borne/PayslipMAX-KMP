package com.payslipmax.pdfparser.ui.screens.friendoffer

import com.payslipmax.pdfparser.billing.SubscriptionState
import com.payslipmax.pdfparser.ui.platform.FriendOfferStore
import com.payslipmax.pdfparser.ui.screens.backupDateText
import com.payslipmax.pdfparser.ui.theme.AppStringsFriendOffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The notice exists so a friend is never surprised by a Play charge: it must fire only for a free period that will renew
 * within 7 days, and never for a paid year, a cancelled plan, an inactive state, or a store whose offer does not renew.
 */
class FriendOfferRenewalNoticeTest {
    private val day = 24L * 60 * 60 * 1000
    private val now = 1_800_000_000_000L
    private val config = FriendOfferConfig.DEFAULT

    private fun active(
        expiresInMs: Long,
        free: Boolean = true,
        renewing: Boolean = true,
    ) = SubscriptionState.Active(expirationTimestampMs = now + expiresInMs, autoRenewing = renewing, inFreeOfferPeriod = free)

    private fun notice(
        state: SubscriptionState,
        store: FriendOfferStore = FriendOfferStore.PLAY,
    ) = FriendOfferRenewalNotice.forState(state, store, config, now)

    @Test
    fun showsForAFreeRenewingPeriodEndingWithinSevenDays() {
        assertNotNull(notice(active(3 * day)))
        assertNotNull(notice(active(7 * day)))
    }

    @Test
    fun hiddenBeyondSevenDays() {
        assertNull(notice(active(7 * day + 1)))
    }

    @Test
    fun hiddenForAPaidYear() {
        assertNull(notice(active(3 * day, free = false)))
    }

    @Test
    fun hiddenForACancelledSubscription() {
        assertNull(notice(active(3 * day, renewing = false)))
    }

    @Test
    fun hiddenWhenInactiveUnknownOrAlreadyExpired() {
        assertNull(notice(SubscriptionState.Inactive))
        assertNull(notice(SubscriptionState.Unknown))
        assertNull(notice(active(-1)))
        assertNull(notice(SubscriptionState.Active(expirationTimestampMs = 0L, inFreeOfferPeriod = true)))
    }

    @Test
    fun hiddenOnAppleWhoseOfferDoesNotRenew() {
        assertNull(notice(active(3 * day), FriendOfferStore.APP_STORE))
    }

    @Test
    fun textShowsTheExpiryDateThePriceAndWhereToCancel() {
        val expiry = now + 3 * day
        val text = assertNotNull(notice(active(3 * day)))
        assertEquals(AppStringsFriendOffer.renewalNotice(backupDateText(expiry), FriendOfferStore.PLAY), text)
        assertTrue(text.contains(backupDateText(expiry)))
        assertTrue(text.contains(FriendOfferConfig.ANNUAL_PRICE_INR.toString()))
    }
}
