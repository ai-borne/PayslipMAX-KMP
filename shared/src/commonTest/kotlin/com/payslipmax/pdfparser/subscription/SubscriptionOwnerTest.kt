package com.payslipmax.pdfparser.subscription

import com.payslipmax.pdfparser.billing.BillingManager
import com.payslipmax.pdfparser.billing.NoStoreBillingManager
import com.payslipmax.pdfparser.billing.PurchaseFailure
import com.payslipmax.pdfparser.billing.PurchaseResult
import com.payslipmax.pdfparser.billing.SubscriptionState
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.testing.FakeBillingManager
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.SlowSettingsDao
import com.payslipmax.pdfparser.testing.testSubscriptions
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * WHY (docs/Plan/17 P11): one class owns access and is the only writer of the stored flag, from the store's own word. A flag written from anything
 * else gave Premium away at the next start without a connection (S1), and a screen that did not follow the store stayed locked after paying (S2).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SubscriptionOwnerTest {
    private val gate = FeatureGate.PREMIUM_INTELLIGENCE

    private suspend fun daoWith(isPremium: Boolean) = FakePayslipDao().apply { insertSettings(AppSettingsEntity(isPremiumEnabled = isPremium)) }

    /** What an open screen was told, in order. */
    private fun TestScope.heardBy(subscriptions: SubscriptionManager): List<Boolean> =
        mutableListOf<Boolean>().also { heard -> backgroundScope.launch { subscriptions.access(gate).collect { heard += it } } }

    @Test
    fun noResultButTheStoresWordOpensOrStoresAnything() =
        runTest {
            val results =
                PurchaseFailure.values().map { PurchaseResult.Failed(it) } +
                    listOf(PurchaseResult.UserCancelled, PurchaseResult.Pending, PurchaseResult.NotActiveYet, PurchaseResult.Success)
            results.forEach { result ->
                val dao = daoWith(false)
                val store = FakeBillingManager(SubscriptionState.Inactive).apply { answer = result }
                val subscriptions = testSubscriptions(dao, store)

                store.launchBillingFlow()
                store.restorePurchases()

                assertFalse(subscriptions.hasAccess(gate), "$result")
                assertEquals(false, dao.getSettings()?.isPremiumEnabled, "$result")
            }
        }

    @Test
    fun anOpenScreenFollowsTheStoreTheFlagAndTheOverride() =
        runTest {
            val dao = daoWith(false)
            val store = FakeBillingManager(SubscriptionState.Unknown)
            val subscriptions = testSubscriptions(dao, store, scope = backgroundScope, isDebug = { true })
            subscriptions.setDevOverride(DevOverride.FOLLOW_FLAG)
            val heard = heardBy(subscriptions)
            runCurrent()

            listOf(SubscriptionState.Active(), SubscriptionState.Inactive).forEach {
                store.setSubscriptionState(it)
                runCurrent()
            }
            subscriptions.setDevOverride(DevOverride.FORCE_PRO)
            runCurrent()

            assertEquals(listOf(false, true, false, true), heard)
        }

    @Test
    fun notReadYetIsToldApartFromNoPremiumAndNothingIsWritten() =
        runTest {
            val dao = SlowSettingsDao(daoWith(true))
            val subscriptions = testSubscriptions(dao, FakeBillingManager(SubscriptionState.Unknown), scope = backgroundScope)
            runCurrent()
            assertFalse(subscriptions.isRead.value, "the app must be able to wait, or a paying officer sees locks at launch")

            advanceTimeBy(SlowSettingsDao.SETTINGS_DELAY_MS + 1)
            runCurrent()

            assertTrue(subscriptions.isRead.value && subscriptions.hasAccess(gate))
            assertEquals(0, dao.settingsWrites, "nobody asked for a change")
        }

    @Test
    fun theStoresAnswerIsWrittenOnceAndOnlyWhenItChangesSomething() =
        runTest {
            val dao = SlowSettingsDao(daoWith(true))
            val store = FakeBillingManager(SubscriptionState.Active(expirationTimestampMs = 1L))
            testSubscriptions(dao, store, scope = backgroundScope)
            advanceTimeBy(1_000)
            store.setSubscriptionState(SubscriptionState.Active(expirationTimestampMs = 2L))
            advanceTimeBy(1_000)

            assertEquals(0, dao.settingsWrites)
        }

    @Test
    fun aFlagThatCannotBeWrittenNeitherClosesTheAppNorStopsTheNextAnswer() =
        runTest {
            val dao = FailingOnceDao(daoWith(false))
            val store = FakeBillingManager(SubscriptionState.Active())
            val subscriptions = testSubscriptions(dao, store, scope = backgroundScope)
            runCurrent()
            assertTrue(subscriptions.hasAccess(gate), "the store said yes; a full phone does not change that")

            store.setSubscriptionState(SubscriptionState.Inactive)
            runCurrent()
            store.setSubscriptionState(SubscriptionState.Active())
            runCurrent()

            assertEquals(true, dao.getSettings()?.isPremiumEnabled)
        }

    @Test
    fun theStandInIsLeftAsSoonAsThereIsAStoreAndNeverTakesPremiumAway() =
        runTest {
            var manager: BillingManager = NoStoreBillingManager()
            val dao = daoWith(true)
            val subscriptions = SubscriptionManager(AppSettingsStore(dao), { manager }, backgroundScope, { false }, { false }, { false })
            runCurrent()
            assertTrue(subscriptions.hasAccess(gate), "no store to ask is not a No")

            val store = FakeBillingManager(SubscriptionState.Inactive)
            manager = store
            val heard = heardBy(subscriptions) // the next screen that opens
            runCurrent()

            assertEquals(false, heard.last(), "the real store must be heard without a restart")
            assertEquals(false, dao.getSettings()?.isPremiumEnabled)
            manager = NoStoreBillingManager()
            store.setSubscriptionState(SubscriptionState.Active())
            advanceUntilIdle()
            assertTrue(subscriptions.hasAccess(gate), "and never given up for a stand-in again")
        }

    /** A phone that is full the first time the flag is written. */
    private class FailingOnceDao(private val dao: FakePayslipDao) : PayslipDao by dao {
        private var hasFailed = false

        override suspend fun insertSettings(settings: AppSettingsEntity) {
            if (!hasFailed) {
                hasFailed = true
                error("disk full")
            }
            dao.insertSettings(settings)
        }
    }
}
