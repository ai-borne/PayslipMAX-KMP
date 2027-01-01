package com.payslipmax.pdfparser.ui

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.billing.BillingManager
import com.payslipmax.pdfparser.billing.FakeBillingManager
import com.payslipmax.pdfparser.crypto.CryptoHelper
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.domain.Officer
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.SlowSettingsDao
import com.payslipmax.pdfparser.testing.SyntheticLeaveAccumulation
import com.payslipmax.pdfparser.ui.theme.AppStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * WHY (docs/Plan/17 P5): the app decides once, from the first settings it receives, whether it starts locked. If default settings ("no
 * lock") ever arrived while the database is still being read, the app would open unlocked and stay so. Every view model here waits for a
 * slow database.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PayslipViewModelColdStartTest {
    private val main = StandardTestDispatcher()
    private val stored = FakePayslipDao()
    private val slowDao = SlowSettingsDao(stored)
    private val parser = FakePdfParser()
    private val built = mutableListOf<PayslipViewModel>()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(main)

    @AfterTest
    fun tearDown() {
        built.forEach { it.viewModelScope.cancel() }
        main.scheduler.runCurrent()
        Dispatchers.resetMain()
    }

    private fun startApp(billing: BillingManager = FakeBillingManager()) =
        testPayslipViewModel(repository = PayslipRepository(slowDao, parser, main), settingsStore = AppSettingsStore(slowDao), billingManager = billing).also(built::add)

    private suspend fun storePin() = stored.insertSettings(AppSettingsEntity(isLockEnabled = true, appPinHash = CryptoHelper.sha256(PIN)))

    @Test
    fun aColdStartWithASlowDatabaseEndsLocked() =
        runTest {
            storePin()

            val viewModel = startApp()
            runCurrent()
            assertFalse(viewModel.uiState.value.isLockEnabled, "premise: the database has not answered yet")
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.isLockEnabled)
            assertTrue(viewModel.uiState.value.isAppLocked, "a late answer must still lock the app")
        }

    /** Android builds a new view model when the activity is recreated (a dark-mode switch does it); it must ask for the PIN again. */
    @Test
    fun theViewModelOfARecreatedActivityAlsoStartsLocked() =
        runTest {
            storePin()
            val first = startApp()
            advanceUntilIdle()
            assertTrue(first.verifyPin(PIN))

            val second = startApp()
            advanceUntilIdle()

            assertTrue(second.uiState.value.isAppLocked)
            assertFalse(first.uiState.value.isAppLocked, "the first one was unlocked with the PIN and stays so")
        }

    @Test
    fun anotherSettingChangingNeitherUnlocksNorLocksTheApp() =
        runTest {
            storePin()
            val viewModel = startApp()
            advanceUntilIdle()

            stored.insertSettings(stored.getSettings()!!.copy(appTheme = "dark"))
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.isAppLocked, "still waiting for the PIN")

            assertTrue(viewModel.verifyPin(PIN))
            stored.insertSettings(stored.getSettings()!!.copy(appTheme = "light"))
            advanceUntilIdle()
            assertFalse(viewModel.uiState.value.isAppLocked, "already unlocked")
        }

    /**
     * D1 (docs/Plan/17): with a PAN typed in Settings only that PAN counts. Asked before the settings have been read, "not read yet" must not
     * pass for "no PAN typed", or the PDF would be compared with the stored payslips and another officer's PDF could remove the PIN.
     */
    @Test
    fun forgotPinAskedBeforeTheSettingsAreReadStillGoesByTheTypedPan() =
        runTest {
            val strangers = SyntheticLeaveAccumulation.payslip(2026, 4).copy(officer = Officer("Stranger", "ACC", OTHER_PAN))
            stored.insertSettings(AppSettingsEntity(isLockEnabled = true, appPinHash = CryptoHelper.sha256(PIN), profilePanNumber = TYPED_PAN))
            stored.insertPayslip(strangers.toEncryptedEntity())
            parser.result = Result.success(strangers)
            val viewModel = startApp()
            runCurrent()
            assertFalse(viewModel.uiState.value.isLockEnabled, "premise: the settings have not been read yet")

            var result: Result<Unit>? = null
            viewModel.resetPinWithPdf(byteArrayOf(1), "pw") { result = it }
            advanceUntilIdle()

            assertEquals(AppStrings.lockScreenResetErrorMismatch, result?.exceptionOrNull()?.message)
            assertTrue(viewModel.uiState.value.isAppLocked)
            assertEquals(CryptoHelper.sha256(PIN), stored.getSettings()?.appPinHash)
        }

    /** The store repeats its answer at every launch. Writing the same value again would be a needless database write each time. */
    @Test
    fun premiumIsWrittenOnlyWhenItChanges() =
        runTest {
            val viewModel = startApp()
            advanceUntilIdle()

            viewModel.setPremiumEnabled(false)
            advanceUntilIdle()
            assertEquals(0, slowDao.settingsWrites, "not Premium already")

            viewModel.setPremiumEnabled(true)
            advanceUntilIdle()
            viewModel.setPremiumEnabled(true)
            advanceUntilIdle()
            assertEquals(1, slowDao.settingsWrites)
            assertEquals(true, stored.getSettings()?.isPremiumEnabled)
        }

    private companion object {
        const val PIN = "1234"
        const val TYPED_PAN = "ABCPE1234F"
        const val OTHER_PAN = "XYZPQ9876K"
    }
}
