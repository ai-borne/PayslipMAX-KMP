package com.payslipmax.pdfparser.ui.settings

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.di.settingsModule
import com.payslipmax.pdfparser.domain.Officer
import com.payslipmax.pdfparser.onboarding.OnboardingManager
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.telemetry.GemmaInstallTelemetry
import com.payslipmax.pdfparser.testing.FakeGemmaInstallTelemetry
import com.payslipmax.pdfparser.testing.FakeOnboardingStorage
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.SyntheticLeaveAccumulation
import com.payslipmax.pdfparser.ui.PayslipViewModel
import com.payslipmax.pdfparser.ui.corrections.testCorrections
import com.payslipmax.pdfparser.ui.history.HistoryViewModel
import com.payslipmax.pdfparser.ui.history.testHistory
import com.payslipmax.pdfparser.ui.premium.premiumTestModule
import com.payslipmax.pdfparser.ui.screens.DashboardScreen
import com.payslipmax.pdfparser.ui.screens.PayslipReplicaDetailScreen
import com.payslipmax.pdfparser.ui.testPayslipViewModel
import com.payslipmax.pdfparser.ui.theme.AppStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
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

/**
 * WHY (docs/Plan/17 P5): on the iPhone every pushed screen is a Compose tree of its own, which asks Koin for the preferences again. If it
 * got a new copy, that copy would still be waiting for the database, so the screen would open in the phone's theme with the PDF's officer
 * details and change a moment later. Here the database never answers again once the app is running: what a later screen shows, it was given
 * ready. Run on Android by `ScreenOpenedLaterTest` and on Kotlin/Native by `ScreenOpenedLaterIosTest`. Every value is made up.
 */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTestApi::class)
abstract class ScreenOpenedLaterContract {
    private val main = StandardTestDispatcher(TestCoroutineScheduler())

    // The settings have a clock of their own: Compose's waitForIdle also runs Main's, and would let the database answer. The `flow { }` is
    // needed: the fake hands out a StateFlow, on which `flowOn` does nothing.
    private val storage = StandardTestDispatcher(TestCoroutineScheduler())
    private val dao = FakePayslipDao()
    private val slowDao =
        object : PayslipDao by dao {
            override fun getSettingsFlow() = flow { emitAll(dao.getSettingsFlow()) }.flowOn(storage)
        }
    private lateinit var koin: KoinApplication
    private lateinit var viewModel: PayslipViewModel
    private var laterScreenIsOpen by mutableStateOf(false)

    @BeforeTest
    fun setUpApp() {
        Dispatchers.setMain(main)
        val payslip = SyntheticLeaveAccumulation.payslip(2024, 8).copy(officer = Officer("Name On The Pdf", PDF_CDA, "AB*****34F"))
        runBlocking { dao.insertPayslip(payslip.toEncryptedEntity()) }
        koin =
            koinApplication {
                modules(
                    settingsModule(),
                    premiumTestModule(),
                    module {
                        single { AppSettingsStore(slowDao) }
                        single<GemmaInstallTelemetry> { FakeGemmaInstallTelemetry() }
                        single { viewModel.testCorrections() }
                        single { viewModel.testHistory() }
                        single { OnboardingManager(FakeOnboardingStorage(hasCompletedOnboarding = true, hasSeenUploadCoachmark = true)) }
                    },
                )
            }
    }

    @AfterTest
    fun tearDownApp() {
        viewModel.viewModelScope.cancel()
        koin.koin.get<PreferencesViewModel>().viewModelScope.cancel()
        repeat(2) {
            main.scheduler.runCurrent()
            storage.scheduler.runCurrent()
        }
        koin.close()
        Dispatchers.resetMain()
    }

    /** The app has started and has read [settings]; from here on the database is silent. */
    private fun startApp(settings: AppSettingsEntity) {
        runBlocking { dao.insertSettings(settings) }
        viewModel = testPayslipViewModel(PayslipRepository(dao, FakePdfParser(), Dispatchers.Unconfined), koin.koin.get())
        koin.koin.get<PreferencesViewModel>()
        repeat(2) {
            main.scheduler.runCurrent()
            storage.scheduler.runCurrent()
        }
        main.scheduler.runCurrent()
    }

    private fun ComposeUiTest.coloursOfAScreenOpenedLater(): List<Boolean> {
        val isDark = mutableListOf<Boolean>()
        setContent {
            KoinIsolatedContext(koin) {
                PreferredTheme {}
                if (laterScreenIsOpen) {
                    PreferredTheme {
                        val background = MaterialTheme.colorScheme.background
                        SideEffect { isDark += background.luminance() < 0.5f }
                    }
                }
            }
        }
        waitForIdle()
        laterScreenIsOpen = true
        waitForIdle()
        return isDark
    }

    // Both themes, because one of them is always the phone's own, and a screen that wrongly started with "system" would look right in it.
    @Test
    fun aStoredDarkThemeIsInTheVeryFirstFrame() =
        runComposeUiTest {
            startApp(AppSettingsEntity(appTheme = "dark"))

            assertEquals(setOf(true), coloursOfAScreenOpenedLater().toSet())
        }

    @Test
    fun aStoredLightThemeIsInTheVeryFirstFrame() =
        runComposeUiTest {
            startApp(AppSettingsEntity(appTheme = "light"))

            assertEquals(setOf(false), coloursOfAScreenOpenedLater().toSet())
        }

    /** The choice "system" must keep following the phone. */
    @Test
    fun theSystemThemeFollowsThePhone() =
        runComposeUiTest {
            startApp(AppSettingsEntity(appTheme = "system"))
            var phoneIsDark = false
            var appIsDark: Boolean? = null
            setContent {
                phoneIsDark = isSystemInDarkTheme()
                KoinIsolatedContext(koin) { PreferredTheme { appIsDark = MaterialTheme.colorScheme.background.luminance() < 0.5f } }
            }
            waitForIdle()

            assertEquals<Boolean?>(phoneIsDark, appIsDark)
        }

    @Test
    fun theDashboardOpensWithTheTypedProfile() =
        runComposeUiTest {
            startApp(PROFILE)
            setContent { KoinIsolatedContext(koin) { PreferredTheme { DashboardScreen(viewModel = viewModel, onPickPdf = {}) } } }

            onNodeWithText("${AppStrings.cdaInfoLabel}: $TYPED_CDA").assertExists()
            onNodeWithText("${AppStrings.cdaInfoLabel}: $PDF_CDA").assertDoesNotExist()
        }

    @Test
    fun aPayslipOpensWithTheTypedProfile() =
        runComposeUiTest {
            startApp(PROFILE)
            koin.koin.get<HistoryViewModel>().openPayslip("08/2024")
            setContent { KoinIsolatedContext(koin) { PreferredTheme { PayslipReplicaDetailScreen(viewModel = viewModel, onBack = {}) } } }

            onNodeWithText("${AppStrings.replicaOfficerPrefix}Typed Name").assertExists()
            onNodeWithText("${AppStrings.replicaCdaPrefix}$TYPED_CDA").assertExists()
            onNodeWithText("${AppStrings.replicaPanPrefix}$TYPED_PAN").assertExists()
        }

    private companion object {
        const val PDF_CDA = "00/000/000000X"
        const val TYPED_CDA = "99/999/999999Z"
        const val TYPED_PAN = "ABCPE1234F"
        val PROFILE = AppSettingsEntity(profileName = "Typed Name", profileCdaNumber = TYPED_CDA, profilePanNumber = TYPED_PAN)
    }
}
