package com.payslipmax.pdfparser.ui.premium

import com.payslipmax.pdfparser.billing.BillingManager
import com.payslipmax.pdfparser.billing.NoStoreBillingManager
import com.payslipmax.pdfparser.billing.PurchaseFailure
import com.payslipmax.pdfparser.billing.PurchaseResult
import com.payslipmax.pdfparser.billing.SubscriptionState
import com.payslipmax.pdfparser.testing.FakeBillingManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** WHY (docs/Plan/17 P11): a purchase is real money. Two at once could pay twice (S5), and one whose end is lost leaves the officer guessing (S4). */
@OptIn(ExperimentalCoroutinesApi::class)
class PurchaseViewModelTest {
    private val store = FakeBillingManager(SubscriptionState.Inactive)
    private val purchases = PurchaseViewModel { store }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun start(job: PurchaseJob) = if (job == PurchaseJob.BUY) purchases.buy() else purchases.restore()

    @Test
    fun twoFastTapsStartOnePurchaseAndBuyAndRestoreNeverOverlap() =
        PurchaseJob.entries.forEach { first ->
            val before = store.purchases + store.restores
            store.hold()
            start(first)
            start(first)
            purchases.buy()
            purchases.restore()

            assertEquals(PurchaseUiState.Running(first), purchases.state.value)
            assertEquals(1, store.purchases + store.restores - before, "$first")
            store.release()
            assertEquals(PurchaseUiState.Ended(first, PurchaseResult.Success), purchases.state.value)
        }

    @Test
    fun theResultWaitsUntilItIsPutAwayAndARunningOneCannotBe() {
        store.hold()
        purchases.restore()
        purchases.dismiss() // the sheet was closed
        assertEquals(PurchaseUiState.Running(PurchaseJob.RESTORE), purchases.state.value, "or a second one could start beside it")

        store.release()
        assertEquals(PurchaseUiState.Ended(PurchaseJob.RESTORE, PurchaseResult.Success), purchases.state.value)
        purchases.dismiss()
        assertEquals(PurchaseUiState.Idle, purchases.state.value)
    }

    @Test
    fun aCancelledOneLeavesNothingToSay() =
        PurchaseJob.entries.forEach {
            store.answer = PurchaseResult.UserCancelled
            start(it)
            assertEquals(PurchaseUiState.Idle, purchases.state.value)
        }

    @Test
    fun anErrorThatTheStoreThrowsEndsTheRunAndTheNextTryStarts() =
        PurchaseJob.entries.forEach { job ->
            store.failure = IllegalStateException("store text that nobody may see")
            start(job)
            assertEquals(PurchaseUiState.Ended(job, PurchaseResult.Failed(PurchaseFailure.OTHER)), purchases.state.value)

            store.failure = null
            start(job)
            assertEquals(PurchaseUiState.Ended(job, PurchaseResult.Success), purchases.state.value)
        }

    /** The owner's addition to Q7: this model lives as long as the app, so a stand-in it was born with must not stay. */
    @Test
    fun everyTryAsksForTheStoreOfThatMoment() {
        var manager: BillingManager = NoStoreBillingManager()
        val purchases = PurchaseViewModel { manager }
        purchases.buy()
        assertEquals(PurchaseUiState.Ended(PurchaseJob.BUY, PurchaseResult.Failed(PurchaseFailure.NOT_FOR_SALE)), purchases.state.value)

        manager = store
        purchases.buy()
        assertEquals(PurchaseUiState.Ended(PurchaseJob.BUY, PurchaseResult.Success) to 1, purchases.state.value to store.purchases)
    }
}
