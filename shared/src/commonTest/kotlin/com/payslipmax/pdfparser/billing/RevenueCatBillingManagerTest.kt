package com.payslipmax.pdfparser.billing

import com.revenuecat.purchases.kmp.models.CustomerInfo
import com.revenuecat.purchases.kmp.models.EntitlementInfo
import com.revenuecat.purchases.kmp.models.EntitlementInfos
import com.revenuecat.purchases.kmp.models.OwnershipType
import com.revenuecat.purchases.kmp.models.PeriodType
import com.revenuecat.purchases.kmp.models.Store
import com.revenuecat.purchases.kmp.models.VerificationResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Covers [mapCustomerInfoToSubscriptionState] — the one piece of real business logic in
 * [RevenueCatBillingManager], unit-testable without hitting the RevenueCat SDK/network.
 */
class RevenueCatBillingManagerTest {
    private fun entitlementInfo(
        identifier: String,
        isActive: Boolean,
        willRenew: Boolean,
        expirationDateMillis: Long?,
        periodType: PeriodType = PeriodType.NORMAL,
    ) = EntitlementInfo(
        identifier,
        isActive,
        willRenew,
        periodType,
        null,
        null,
        expirationDateMillis,
        Store.PLAY_STORE,
        "com.payslipmax.pro.yearly",
        null,
        false,
        null,
        null,
        OwnershipType.PURCHASED,
        VerificationResult.NOT_REQUESTED,
    )

    private fun customerInfo(active: Map<String, EntitlementInfo>) =
        CustomerInfo(
            emptySet(),
            emptyMap(),
            emptyMap(),
            emptySet(),
            EntitlementInfos(active, VerificationResult.NOT_REQUESTED),
            0L,
            null,
            null,
            emptyMap(),
            emptyList(),
            "app_user_id",
            null,
            null,
            0L,
        )

    @Test
    fun mapsToActive_whenEntitlementIsActive() {
        val info =
            customerInfo(
                mapOf(
                    REVENUECAT_ENTITLEMENT_ID to
                        entitlementInfo(REVENUECAT_ENTITLEMENT_ID, isActive = true, willRenew = true, expirationDateMillis = 123L),
                ),
            )

        val state = mapCustomerInfoToSubscriptionState(info)

        assertTrue(state is SubscriptionState.Active)
        assertEquals(123L, state.expirationTimestampMs)
        assertTrue(state.autoRenewing)
    }

    @Test
    fun mapsToInactive_whenEntitlementExpired() {
        // EntitlementInfos.active only contains currently-active entitlements, so an expired
        // entitlement is absent from the map entirely — mirroring what the real SDK returns.
        val info = customerInfo(emptyMap())

        assertEquals(SubscriptionState.Inactive, mapCustomerInfoToSubscriptionState(info))
    }

    @Test
    fun mapsToInactive_whenNoEntitlementPresent() {
        val info = customerInfo(emptyMap())

        assertEquals(SubscriptionState.Inactive, mapCustomerInfoToSubscriptionState(info))
    }

    @Test
    fun mapsToActive_duringAppleGracePeriodOrBillingRetry() {
        val info =
            customerInfo(
                mapOf(
                    REVENUECAT_ENTITLEMENT_ID to
                        entitlementInfo(
                            REVENUECAT_ENTITLEMENT_ID,
                            isActive = true,
                            willRenew = true,
                            expirationDateMillis = 999999L,
                        ),
                ),
            )

        val state = mapCustomerInfoToSubscriptionState(info)
        assertTrue(state is SubscriptionState.Active)
        assertEquals(999999L, state.expirationTimestampMs)
        assertTrue(state.autoRenewing)
    }

    @Test
    fun mapsToActive_whenUserCancelledAutoRenewalButPeriodStillActive() {
        val info =
            customerInfo(
                mapOf(
                    REVENUECAT_ENTITLEMENT_ID to
                        entitlementInfo(
                            REVENUECAT_ENTITLEMENT_ID,
                            isActive = true,
                            willRenew = false,
                            expirationDateMillis = 888888L,
                        ),
                ),
            )

        val state = mapCustomerInfoToSubscriptionState(info)
        assertTrue(state is SubscriptionState.Active)
        assertEquals(888888L, state.expirationTimestampMs)
        kotlin.test.assertFalse(state.autoRenewing)
    }

    @Test
    fun ignoresOtherEntitlements_whenEntitlementIdDoesNotMatch() {
        val info =
            customerInfo(
                mapOf(
                    "some_other_entitlement" to
                        entitlementInfo("some_other_entitlement", isActive = true, willRenew = true, expirationDateMillis = 999L),
                ),
            )

        assertEquals(SubscriptionState.Inactive, mapCustomerInfoToSubscriptionState(info))
    }

    private fun mappedFreeOfferFlag(periodType: PeriodType): Boolean {
        val state =
            mapCustomerInfoToSubscriptionState(
                customerInfo(mapOf(REVENUECAT_ENTITLEMENT_ID to entitlementInfo(REVENUECAT_ENTITLEMENT_ID, true, true, 1L, periodType))),
            )
        return (state as SubscriptionState.Active).inFreeOfferPeriod
    }

    // Why: the Friend Offer renewal notice must fire for a free promo period and never for a paid year.
    @Test
    fun trialAndIntroPeriodsAreFreeOfferPeriods() {
        assertTrue(mappedFreeOfferFlag(PeriodType.TRIAL))
        assertTrue(mappedFreeOfferFlag(PeriodType.INTRO))
    }

    @Test
    fun aNormalPaidPeriodIsNotAFreeOfferPeriod() {
        assertEquals(false, mappedFreeOfferFlag(PeriodType.NORMAL))
    }

    // Why: the support report may carry RevenueCat's random anonymous ID so support can find the purchase, but never an ID that
    // names the person. If the app ever signs users in with a custom ID (such as an email), it must not reach a support email.
    @Test
    fun anAnonymousAppUserIdIsKeptForTheSupportReport() {
        val id = "\$RCAnonymousID:0123456789abcdef0123456789abcdef"
        assertEquals(id, anonymousAppUserIdOrNull(id))
    }

    @Test
    fun aCustomOrMalformedAppUserIdIsDropped() {
        assertNull(anonymousAppUserIdOrNull("officer@example.com"))
        assertNull(anonymousAppUserIdOrNull("PMX-A7F39C"))
        assertNull(anonymousAppUserIdOrNull("\$RCAnonymousID:officer@example.com"))
        assertNull(anonymousAppUserIdOrNull("\$RCAnonymousID:0123456789abcdef0123456789abcde"))
        assertNull(anonymousAppUserIdOrNull("\$RCAnonymousID:0123456789abcdef0123456789abcdef\nName: X"))
        assertNull(anonymousAppUserIdOrNull(""))
        assertNull(anonymousAppUserIdOrNull(null))
    }

    /** S1: "success" from the store without the entitlement is not Premium, and must not be announced as such. */
    @Test
    fun aPurchaseOrARestoreIsASuccessOnlyWithTheEntitlement() {
        val premium = customerInfo(mapOf(REVENUECAT_ENTITLEMENT_ID to entitlementInfo(REVENUECAT_ENTITLEMENT_ID, isActive = true, willRenew = true, expirationDateMillis = 1L)))
        val other = customerInfo(mapOf("premium" to entitlementInfo("premium", isActive = true, willRenew = true, expirationDateMillis = 1L)))

        assertEquals(PurchaseResult.Success to PurchaseResult.Success, purchaseResultOf(premium) to restoreResultOf(premium))
        listOf(other, customerInfo(emptyMap())).forEach {
            assertEquals(PurchaseResult.NotActiveYet, purchaseResultOf(it))
            assertEquals(PurchaseResult.Failed(PurchaseFailure.NOTHING_TO_RESTORE), restoreResultOf(it))
        }
    }
}
