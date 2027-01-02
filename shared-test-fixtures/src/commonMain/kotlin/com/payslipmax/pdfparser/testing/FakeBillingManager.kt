package com.payslipmax.pdfparser.testing

import com.payslipmax.pdfparser.billing.BillingManager
import com.payslipmax.pdfparser.billing.PurchaseFailure
import com.payslipmax.pdfparser.billing.PurchaseResult
import com.payslipmax.pdfparser.billing.SubscriptionState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * A store in memory. It lives with the tests and not in the app, because a shipped copy would give Premium away on Restore (docs/Plan/17 P11).
 *
 * By itself it answers at once, and a purchase that succeeds makes Premium active, as the real store nearly always does. A test takes either
 * apart: [hold] keeps the answer back, and [answer] sets a result without touching [subscriptionState].
 */
class FakeBillingManager(
    initialState: SubscriptionState = SubscriptionState.Unknown,
) : BillingManager {
    private val _subscriptionState = MutableStateFlow(initialState)
    override val subscriptionState: StateFlow<SubscriptionState> = _subscriptionState.asStateFlow()

    /** What every purchase and restore ends with; null is a success that makes Premium active. */
    var answer: PurchaseResult? = null

    /** Thrown by the next purchases and restores instead of an answer. */
    var failure: Exception? = null
    var fakeFormattedPrice: String? = null
    var fakeAnonymousAppUserId: String? = null

    var purchases = 0
        private set
    var restores = 0
        private set
    private var gate: CompletableDeferred<Unit>? = null

    /** From now on the store takes its time, until [release]. */
    fun hold() {
        gate = CompletableDeferred()
    }

    fun release() {
        gate?.complete(Unit)
        gate = null
    }

    /** How many are listening to the store now. */
    val listeners: Int get() = _subscriptionState.subscriptionCount.value

    override suspend fun launchBillingFlow(): PurchaseResult {
        purchases++
        return end()
    }

    override suspend fun restorePurchases(): PurchaseResult {
        restores++
        return end()
    }

    private suspend fun end(): PurchaseResult {
        gate?.await()
        failure?.let { throw it }
        answer?.let { return it }
        _subscriptionState.value = SubscriptionState.Active()
        return PurchaseResult.Success
    }

    override suspend fun getFormattedPrice(): String? = fakeFormattedPrice

    override fun anonymousAppUserId(): String? = fakeAnonymousAppUserId

    fun setSubscriptionState(state: SubscriptionState) {
        _subscriptionState.value = state
    }

    companion object {
        fun failing(reason: PurchaseFailure) = FakeBillingManager(SubscriptionState.Inactive).apply { answer = PurchaseResult.Failed(reason) }
    }
}
