package com.payslipmax.pdfparser.ui

import com.payslipmax.pdfparser.billing.FakeBillingManager
import com.payslipmax.pdfparser.billing.SubscriptionState
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.domain.AppIntegrityStatus
import com.payslipmax.pdfparser.domain.FakeAppIntegrityChecker
import com.payslipmax.pdfparser.insights.gemma.BaseModelInstallState
import com.payslipmax.pdfparser.insights.gemma.GemmaBaseModelInstaller
import com.payslipmax.pdfparser.insights.gemma.GemmaModelFileOps
import com.payslipmax.pdfparser.insights.gemma.GemmaModelStorageManager
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * WHY (docs/Plan/17 P2): everything the app does by itself at launch is started from the view model's `init`. Nobody calls these steps
 * by hand, so if an edit to `init` drops one, no other test need notice. Each step is checked by its result.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PayslipViewModelStartupTest {
    private class RecordingInstaller : GemmaBaseModelInstaller {
        override val state = MutableStateFlow<BaseModelInstallState>(BaseModelInstallState.NeedsUserConfirmation)
        var installs = 0

        override suspend fun install() {
            installs++
        }
    }

    private object NoModelOnDisk : GemmaModelFileOps {
        override fun exists(path: String) = false
    }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun startingTheAppRunsEveryStartupStep() =
        runTest {
            val dao = FakePayslipDao()
            val repository = PayslipRepository(dao, FakePdfParser(), Dispatchers.Unconfined)
            repository.seedMockData()
            dao.insertSettings(AppSettingsEntity(isLockEnabled = true, appPinHash = "hash"))
            val installer = RecordingInstaller()

            val viewModel =
                PayslipViewModel(
                    repository = repository,
                    settingsStore = AppSettingsStore(dao),
                    gemmaBaseModelInstaller = installer,
                    gemmaModelStorage = GemmaModelStorageManager(storageDir = { "/none" }, fileOps = NoModelOnDisk, isDeviceSupported = { true }),
                    appIntegrityChecker = FakeAppIntegrityChecker(AppIntegrityStatus.Sideloaded("test")),
                    billingManager = FakeBillingManager(SubscriptionState.Active()).apply { fakeFormattedPrice = "price" },
                )

            val state = viewModel.uiState.value
            assertFalse(state.appIntegrityStatus.isAllowedToRun, "the integrity check must run")
            assertTrue(state.payslips.isNotEmpty() && !state.isLoading, "the payslips must load")
            assertTrue(state.isAppLocked, "the settings must load, and an app with a PIN must start locked")
            assertTrue(state.isPremiumEnabled, "the store's subscription must be followed")
            assertTrue(state.isWaitingForWifi, "the model download must be followed")
            assertEquals(1, installer.installs, "a missing model must be asked for once")
            assertEquals("price", viewModel.premiumPriceState.value, "the price must be fetched")
        }
}
