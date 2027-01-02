package com.payslipmax.pdfparser.ui.premium

import com.payslipmax.pdfparser.billing.PurchaseFailure
import com.payslipmax.pdfparser.billing.PurchaseResult
import com.payslipmax.pdfparser.billing.SubscriptionState
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.testing.FakeBillingManager
import com.payslipmax.pdfparser.testing.FakePayslipDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The store's word, the stored flag and what is open, together: buying through the real purchase model, the real owner of access and one database. */
@OptIn(ExperimentalCoroutinesApi::class)
class SubscriptionLifecycleSyncTest {
    private val dao = FakePayslipDao()
    private val started = mutableListOf<TestPremium>()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() {
        started.forEach { it.close() }
        Dispatchers.resetMain()
    }

    private suspend fun start(
        store: FakeBillingManager,
        stored: Boolean,
    ): TestPremium {
        dao.insertSettings(AppSettingsEntity(isPremiumEnabled = stored))
        return TestPremium(dao, store).also(started::add)
    }

    private suspend fun openAndStored(app: TestPremium) = app.isOpen to dao.getSettings()?.isPremiumEnabled

    @Test
    fun activeSubscriptionState_syncsTrueToRoomDb() =
        runTest { assertEquals(true to true, openAndStored(start(FakeBillingManager(SubscriptionState.Active()), stored = false))) }

    @Test
    fun inactiveSubscriptionState_syncsFalseToRoomDb() =
        runTest { assertEquals(false to false, openAndStored(start(FakeBillingManager(SubscriptionState.Inactive), stored = true))) }

    @Test
    fun unknownOfflineState_preservesExistingRoomDbEntitlement() =
        runTest { assertEquals(true to true, openAndStored(start(FakeBillingManager(SubscriptionState.Unknown), stored = true))) }

    @Test
    fun stateTransitionFromActiveToInactive_dynamicallyRevokesAccess() =
        runTest {
            val store = FakeBillingManager(SubscriptionState.Active())
            val app = start(store, stored = false)
            assertEquals(true to true, openAndStored(app))

            store.setSubscriptionState(SubscriptionState.Inactive) // it ran out, or was refunded
            assertEquals(false to false, openAndStored(app))
        }

    @Test
    fun aConfirmedPurchaseOrRestoreOpensPremiumAndIsStored() =
        PurchaseJob.entries.forEach { job ->
            runTest {
                val store = FakeBillingManager(SubscriptionState.Inactive)
                val app = start(store, stored = false)
                val purchases = PurchaseViewModel { store }

                if (job == PurchaseJob.BUY) purchases.buy() else purchases.restore()

                assertEquals(PurchaseUiState.Ended(job, PurchaseResult.Success), purchases.state.value)
                assertEquals(true to true, openAndStored(app))
            }
        }

    /** S1: a "success" without the entitlement stored Premium, and the next start without a connection opened everything. */
    @Test
    fun noOtherEndOpensAnythingNowOrAtTheNextStartOfflineAndALateEntitlementStillDoes() =
        runTest {
            val ends = PurchaseFailure.entries.map { PurchaseResult.Failed(it) } + PurchaseResult.Pending + PurchaseResult.NotActiveYet + PurchaseResult.UserCancelled
            ends.forEach { end ->
                val store = FakeBillingManager(SubscriptionState.Inactive).apply { answer = end }
                val app = start(store, stored = false)
                val purchases = PurchaseViewModel { store }

                purchases.buy()
                purchases.restore()

                assertEquals(false to false, openAndStored(app), "$end")
                assertEquals(false, TestPremium(dao, FakeBillingManager(SubscriptionState.Unknown)).also(started::add).isOpen, "the next start, after $end")
                store.setSubscriptionState(SubscriptionState.Active())
                assertEquals(true to true, openAndStored(app), "the store confirms it later, after $end")
            }
        }
}
