package com.payslipmax.pdfparser.ui

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.billing.SubscriptionState
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.domain.Officer
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.testing.FakeBillingManager
import com.payslipmax.pdfparser.testing.FakeGemmaInstallTelemetry
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.SlowSettingsDao
import com.payslipmax.pdfparser.testing.SyntheticLeaveAccumulation
import com.payslipmax.pdfparser.testing.testSubscriptions
import com.payslipmax.pdfparser.ui.settings.PreferencesViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Bug B6 (docs/Plan/17): each setting used to be saved by reading the whole row, changing one field and writing the whole row back. Two such
 * saves at the same moment both read the old row, so the second write put the first one's old value back. Here the real view models save
 * together over a slow database.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsSavedTogetherTest {
    private val main = StandardTestDispatcher()
    private val stored = FakePayslipDao()
    private val slowDao = SlowSettingsDao(stored)
    private val parser = FakePdfParser()
    private lateinit var settingsStore: AppSettingsStore
    private lateinit var viewModel: PayslipViewModel
    private lateinit var preferences: PreferencesViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(main)
        // One store for all, as in the app: two stores would be two queues, and nothing would wait for anything.
        settingsStore = AppSettingsStore(slowDao)
        viewModel = testPayslipViewModel(PayslipRepository(slowDao, parser, main), settingsStore)
        preferences = PreferencesViewModel(settingsStore, FakeGemmaInstallTelemetry())
    }

    @AfterTest
    fun tearDown() {
        viewModel.viewModelScope.cancel()
        preferences.viewModelScope.cancel()
        main.scheduler.runCurrent()
        Dispatchers.resetMain()
    }

    @Test
    fun aThemeAndATelemetryChoiceSavedTogetherBothSurvive() =
        runTest {
            preferences.setAppTheme("dark")
            preferences.setTelemetryEnabled(false)
            advanceUntilIdle()

            val row = assertNotNull(stored.getSettings())
            assertEquals("dark", row.appTheme)
            assertFalse(row.isTelemetryEnabled)
        }

    /**
     * The store confirms a purchase while "Forgot PIN" removes the PIN: losing one would lock the officer out again or take Premium away. The
     * confirmation can arrive at any point of the reset, so it is tried at every half step of the slow database.
     */
    @Test
    fun premiumAndAPinResetSavedTogetherBothSurvive() =
        runTest {
            parser.result = Result.success(SyntheticLeaveAccumulation.payslip(2026, 4).copy(officer = Officer("Owner", "ACC", PAN)))

            for (arrivesAfter in 0..4 * SlowSettingsDao.SETTINGS_DELAY_MS step SlowSettingsDao.SETTINGS_DELAY_MS / 2) {
                stored.insertSettings(AppSettingsEntity(isLockEnabled = true, appPinHash = "hash", profilePanNumber = PAN))
                val billing = FakeBillingManager(SubscriptionState.Unknown)
                val scope = CoroutineScope(SupervisorJob() + main) // on the clock of the slow database
                testSubscriptions(billing = billing, settingsStore = settingsStore, scope = scope)
                advanceUntilIdle()

                viewModel.resetPinWithPdf(byteArrayOf(1), "pw") { assertTrue(it.isSuccess) }
                advanceTimeBy(arrivesAfter)
                billing.setSubscriptionState(SubscriptionState.Active())
                advanceUntilIdle()
                scope.cancel()

                assertEquals(AppSettingsEntity(isPremiumEnabled = true, profilePanNumber = PAN), stored.getSettings(), "Premium arrived after $arrivesAfter ms")
            }
        }

    private companion object {
        const val PAN = "ABCPE1234F"
    }
}
