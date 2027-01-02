package com.payslipmax.pdfparser

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.crypto.CryptoHelper
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.onboarding.OnboardingManager
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.testing.FakeCrashReporter
import com.payslipmax.pdfparser.testing.FakeGuideRepository
import com.payslipmax.pdfparser.testing.FakeOnboardingStorage
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.SyntheticMonths
import com.payslipmax.pdfparser.testing.testSubscriptions
import com.payslipmax.pdfparser.ui.PayslipViewModel
import com.payslipmax.pdfparser.ui.corrections.testCorrections
import com.payslipmax.pdfparser.ui.datatools.dataToolsTestBindings
import com.payslipmax.pdfparser.ui.history.testHistory
import com.payslipmax.pdfparser.ui.modeldownload.testModelDownload
import com.payslipmax.pdfparser.ui.premium.premiumTestBindings
import com.payslipmax.pdfparser.ui.screens.guide.GuideViewModel
import com.payslipmax.pdfparser.ui.settings.testPreferences
import com.payslipmax.pdfparser.ui.shownList
import com.payslipmax.pdfparser.ui.testPayslipViewModel
import com.payslipmax.pdfparser.ui.theme.AppStrings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.koin.compose.KoinIsolatedContext
import org.koin.core.KoinApplication
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * WHY (docs/Plan/17 P7, owner decision 2027-01-01): with a PIN set, no payslip may show before the lock setting has been read. The list can be
 * ready first: it outlives an Android activity, and the iPhone has no splash that covers the wait. Here the payslips are read and the
 * settings are not. Run on Android by `AppStartsLockedTest` and on Kotlin/Native by `AppStartsLockedIosTest`.
 */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTestApi::class)
abstract class AppStartsLockedContract {
    // The settings have a clock of their own: Compose's waitForIdle also runs Main's, and would let the database answer. The `flow { }` is
    // needed: the fake hands out a StateFlow, on which `flowOn` does nothing.
    private val storage = StandardTestDispatcher(TestCoroutineScheduler())
    private val dao = FakePayslipDao()
    private val slowDao =
        object : PayslipDao by dao {
            override fun getSettingsFlow() = flow { emitAll(dao.getSettingsFlow()) }.flowOn(storage)
        }
    private var premiumAnswer = CompletableDeferred(Unit)
    private val premiumDao =
        object : PayslipDao by dao {
            override fun getSettingsFlow() =
                flow {
                    premiumAnswer.await()
                    emitAll(dao.getSettingsFlow())
                }
        }
    private val payslip = SyntheticMonths.payslip(2024, 8, dsopBalance = 2_200_000.0)
    private lateinit var koin: KoinApplication
    private lateinit var viewModel: PayslipViewModel

    @BeforeTest
    fun setUpApp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        runBlocking { dao.insertPayslip(payslip.toEncryptedEntity()) }
        koin =
            koinApplication {
                modules(
                    module {
                        single { OnboardingManager(FakeOnboardingStorage(hasCompletedOnboarding = true, hasSeenUploadCoachmark = true)) }
                        single { testPreferences(dao) }
                        single { testModelDownload() }
                        single { viewModel.testCorrections() }
                        single { viewModel.testHistory() }
                        dataToolsTestBindings()
                        premiumTestBindings { testSubscriptions(premiumDao) }
                        single { GuideViewModel(FakeGuideRepository(), FakeCrashReporter(), UnconfinedTestDispatcher()) }
                    },
                )
            }
    }

    @AfterTest
    fun tearDownApp() {
        viewModel.viewModelScope.cancel()
        storage.scheduler.runCurrent()
        koin.close()
        Dispatchers.resetMain()
    }

    private fun ComposeUiTest.openApp(settings: AppSettingsEntity) {
        runBlocking { dao.insertSettings(settings) }
        viewModel = testPayslipViewModel(PayslipRepository(dao, FakePdfParser(), Dispatchers.Unconfined), AppSettingsStore(slowDao))
        setContent { KoinIsolatedContext(koin) { App(viewModel = viewModel, onPickPdf = {}, onOpenPdf = { _, _ -> }) } }
        waitForIdle()
        assertEquals(1, viewModel.shownList.size, "premise: the payslips are ready before the settings")
        assertFalse(viewModel.uiState.value.isLockEnabled, "premise: the lock setting has not been read yet")
    }

    private fun ComposeUiTest.readTheSettings() {
        storage.scheduler.runCurrent()
        waitForIdle()
    }

    private fun ComposeUiTest.assertNoPayslipIsShown() {
        onNodeWithTag("dashboard_populated").assertDoesNotExist()
        assertEquals(0, onAllNodesWithText(payslip.monthName, substring = true).fetchSemanticsNodes().size)
    }

    @Test
    fun withAPinNoPayslipShowsBeforeTheLockSettingIsRead() =
        runComposeUiTest {
            openApp(AppSettingsEntity(isLockEnabled = true, appPinHash = CryptoHelper.sha256("1234")))
            assertNoPayslipIsShown()

            readTheSettings()
            assertNoPayslipIsShown()
            onNodeWithText(AppStrings.lockScreenTitle).assertExists()
        }

    /** Only the answer on Premium is missing here: an app that did not wait for it would draw locks for an officer who paid (docs/Plan/17 P11). */
    @Test
    fun nothingShowsBeforeItIsKnownWhoHasPremium() =
        runComposeUiTest {
            premiumAnswer = CompletableDeferred()
            openApp(AppSettingsEntity())
            readTheSettings()
            assertTrue(viewModel.uiState.value.isLockSettingRead, "premise: the lock setting has been read")
            assertEquals(0, onAllNodesWithText(AppStrings.navigationSettings).fetchSemanticsNodes().size)

            premiumAnswer.complete(Unit)
            waitForIdle()
            onNodeWithText(AppStrings.navigationSettings).assertExists()
        }

    @Test
    fun withoutAPinThePayslipsShowAsSoonAsTheSettingsAreRead() =
        runComposeUiTest {
            openApp(AppSettingsEntity())

            readTheSettings()
            onNodeWithTag("dashboard_populated").assertExists()
        }
}
