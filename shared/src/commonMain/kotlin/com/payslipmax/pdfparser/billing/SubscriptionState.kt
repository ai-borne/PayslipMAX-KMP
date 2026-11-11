package com.payslipmax.pdfparser.billing

/**
 * Domain model representing the current user's entitlement state.
 */
sealed class SubscriptionState {
    data class Active(
        val expirationTimestampMs: Long = 0L,
        val autoRenewing: Boolean = true,
        /** True during a free trial or intro period (a store promo code starts one); read-only, never used for gating. */
        val inFreeOfferPeriod: Boolean = false,
    ) : SubscriptionState()

    data object Inactive : SubscriptionState()

    data object Unknown : SubscriptionState()
}
