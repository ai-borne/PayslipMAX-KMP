package com.payslipmax.pdfparser.ui.premium

import com.payslipmax.pdfparser.billing.FakeBillingManager
import com.payslipmax.pdfparser.billing.SubscriptionState
import com.payslipmax.pdfparser.crypto.Secret
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.PayslipBackupService
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.repository.RestoreMode
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.SyntheticMonths
import com.payslipmax.pdfparser.ui.datatools.TestDataTools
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

/**
 * WHY (docs/Plan/17 P11): Premium was paid for on this phone. No launch without a connection and no work on the payslips may take it away or give
 * it, and only the store's own word ends it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PremiumIsKeptTest {
    private val dao = FakePayslipDao()
    private val started = mutableListOf<TestPremium>()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() {
        started.forEach { it.close() }
        Dispatchers.resetMain()
    }

    private fun start(billing: FakeBillingManager = FakeBillingManager(SubscriptionState.Unknown)) = TestPremium(dao, billing).also(started::add)

    private suspend fun store(isPremium: Boolean) = dao.insertSettings(AppSettingsEntity(isPremiumEnabled = isPremium))

    private suspend fun storedPremium() = dao.getSettings()?.isPremiumEnabled

    @Test
    fun aStartWithoutAnAnswerFromTheStoreKeepsWhatWasStored() =
        runTest {
            listOf(true, false).forEach { paid ->
                store(paid)

                assertEquals(paid, start().isOpen, "stored $paid")
                assertEquals(paid, storedPremium(), "no answer is not an answer: nothing may be written")
            }
        }

    @Test
    fun theStoresWordIsRememberedForTheNextStartOffline() =
        runTest {
            store(false)
            val billing = FakeBillingManager(SubscriptionState.Unknown)
            val app = start(billing)

            billing.setSubscriptionState(SubscriptionState.Active())
            assertEquals(true to true, app.isOpen to start().isOpen)

            billing.setSubscriptionState(SubscriptionState.Inactive) // it ran out, or was refunded
            assertEquals(false to false, app.isOpen to start().isOpen, "locked at once, and at the next start")
        }

    @Test
    fun aWipeOfThePayslipsKeepsPremium() =
        runTest {
            listOf(true, false).forEach { paid ->
                store(paid)
                val app = start()
                val repository = PayslipRepository(dao, FakePdfParser(), Dispatchers.Unconfined)

                TestDataTools(repository, AppSettingsStore(dao)).wiper.wipe()

                assertEquals(paid to paid, app.isOpen to storedPremium())
            }
        }

    @Test
    fun aReplaceRestoreKeepsThisPhonesPremiumAndNotTheBackups() =
        runTest {
            val service = PayslipBackupService(dao, Dispatchers.Unconfined)
            listOf(true, false).forEach { paid ->
                dao.insertPayslip(SyntheticMonths.payslip(2024, 8, dsopBalance = 1_000_000.0).toEncryptedEntity())
                store(!paid)
                val backup = service.export(Secret.of("pwd")).getOrThrow()
                store(paid)
                val app = start()

                service.restore(backup, Secret.of("pwd"), RestoreMode.REPLACE).getOrThrow()

                assertEquals(paid to paid, app.isOpen to storedPremium())
            }
        }
}
