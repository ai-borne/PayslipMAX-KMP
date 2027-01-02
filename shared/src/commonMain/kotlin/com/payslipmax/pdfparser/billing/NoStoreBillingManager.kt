package com.payslipmax.pdfparser.billing

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Stands in while there is no store to ask: no app context yet, a test run, or a copy of the app signed under another name. It sells and restores
 * nothing. Its state stays [SubscriptionState.Unknown], never `Inactive`, which would erase the Premium that is stored on the phone.
 */
class NoStoreBillingManager : BillingManager {
    override val subscriptionState: StateFlow<SubscriptionState> = MutableStateFlow(SubscriptionState.Unknown)

    override suspend fun launchBillingFlow(): PurchaseResult = PurchaseResult.Failed(PurchaseFailure.NOT_FOR_SALE)

    override suspend fun restorePurchases(): PurchaseResult = PurchaseResult.Failed(PurchaseFailure.OTHER)

    override suspend fun getFormattedPrice(): String? = null

    override fun anonymousAppUserId(): String? = null
}
