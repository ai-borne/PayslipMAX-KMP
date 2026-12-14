package com.payslipmax.pdfparser.billing

import kotlinx.coroutines.flow.StateFlow

/**
 * Platform-agnostic In-App Purchase and entitlement management interface.
 */
interface BillingManager {
    val subscriptionState: StateFlow<SubscriptionState>

    suspend fun launchBillingFlow(): PurchaseResult

    suspend fun restorePurchases(): PurchaseResult

    /** Live, store-formatted price for the yearly package (e.g. "₹199 / year"), or null if unavailable. */
    suspend fun getFormattedPrice(): String?

    /** RevenueCat's random anonymous user ID for the support report, or null when there is none or it is not anonymous. */
    fun anonymousAppUserId(): String?
}
