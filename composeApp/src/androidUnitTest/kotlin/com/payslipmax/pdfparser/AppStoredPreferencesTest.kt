package com.payslipmax.pdfparser

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.domain.Officer
import com.payslipmax.pdfparser.nav.AppNavState
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.testing.FakeGemmaInstallTelemetry
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.SyntheticLeaveAccumulation
import com.payslipmax.pdfparser.testing.WithTestKoin
import com.payslipmax.pdfparser.testing.preferencesTestModule
import com.payslipmax.pdfparser.testing.testAppModule
import com.payslipmax.pdfparser.ui.PayslipViewModel
import com.payslipmax.pdfparser.ui.corrections.correctionsTestModule
import com.payslipmax.pdfparser.ui.history.testHistory
import com.payslipmax.pdfparser.ui.settings.PreferencesViewModel
import com.payslipmax.pdfparser.ui.settings.testPreferences
import com.payslipmax.pdfparser.ui.testPayslipViewModel
import com.payslipmax.pdfparser.ui.theme.AppStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.Rule
import org.junit.runner.RunWith
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * What the officer saved in Settings, seen in the real `App` after a launch in which Settings is never opened (docs/Plan/17 P5): the
 * telemetry opt-out, the theme and the profile must all be in force from the start. Every value here is made up.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppStoredPreferencesTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val main = StandardTestDispatcher()
    private val dao = FakePayslipDao()
    private val telemetry = FakeGemmaInstallTelemetry()
    private val navState = AppNavState()
    private lateinit var viewModel: PayslipViewModel
    private val history by lazy { viewModel.testHistory() }
    private lateinit var preferences: PreferencesViewModel

    @BeforeTest
    fun setUp() = Dispatchers.setMain(main)

    @AfterTest
    fun tearDown() {
        viewModel.viewModelScope.cancel()
        preferences.viewModelScope.cancel()
        main.scheduler.runCurrent()
        Dispatchers.resetMain()
    }

    private fun launchApp(settings: AppSettingsEntity) {
        val payslip = SyntheticLeaveAccumulation.payslip(2024, 8).copy(officer = Officer("Name On The Pdf", PDF_CDA, "AB*****34F"))
        runBlocking {
            dao.insertSettings(settings)
            dao.insertPayslip(payslip.toEncryptedEntity())
        }
        viewModel = testPayslipViewModel(PayslipRepository(dao, FakePdfParser(), Dispatchers.Unconfined), AppSettingsStore(dao))
        preferences = testPreferences(dao, telemetry)
        composeRule.setContent {
            WithTestKoin(testAppModule(), preferencesTestModule { preferences }, correctionsTestModule { viewModel }, module { single { history } }) {
                App(viewModel = viewModel, onPickPdf = {}, onOpenPdf = { _, _ -> }, navState = navState)
            }
        }
        settle()
    }

    private fun settle() {
        main.scheduler.runCurrent()
        composeRule.waitForIdle()
    }

    /** The window drawn into a bitmap, read at the middle of its left edge, where only the background is. */
    private fun backgroundIsDark(): Boolean {
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        composeRule.runOnUiThread { view.draw(Canvas(bitmap)) }
        return Color(bitmap.getPixel(1, view.height / 2)).luminance() < 0.5f
    }

    /** WHY: applied only when Settings opens, an officer who opted out would be counted again after every restart. */
    @Test
    fun theTelemetryOptOutIsAppliedAtLaunch() {
        launchApp(AppSettingsEntity(isTelemetryEnabled = false))

        assertFalse(telemetry.isEnabled)
    }

    @Test
    fun theTelemetryOptOutIsAppliedEvenBehindTheLockScreen() {
        launchApp(AppSettingsEntity(isTelemetryEnabled = false, isLockEnabled = true, appPinHash = "hash"))

        assertTrue(viewModel.uiState.value.isAppLocked, "premise: the app is waiting for the PIN")
        assertFalse(telemetry.isEnabled)
    }

    @Test
    fun aStoredDarkThemeColoursTheAppOnALightPhone() {
        launchApp(AppSettingsEntity(appTheme = "dark"))

        assertTrue(backgroundIsDark())
    }

    @Test
    @Config(sdk = [34], qualifiers = "night")
    fun aStoredLightThemeColoursTheAppOnADarkPhone() {
        launchApp(AppSettingsEntity(appTheme = "light"))

        assertFalse(backgroundIsDark())
    }

    @Test
    fun theStoredProfileReplacesThePdfsOnDashboardAndOnAPayslipOpenedLater() {
        launchApp(AppSettingsEntity(profileName = "Typed Name", profileCdaNumber = TYPED_CDA, profilePanNumber = TYPED_PAN))

        composeRule.onNodeWithText("${AppStrings.cdaInfoLabel}: $TYPED_CDA").assertExists()
        composeRule.onNodeWithText("${AppStrings.cdaInfoLabel}: $PDF_CDA").assertDoesNotExist()

        composeRule.runOnUiThread {
            history.openPayslip("08/2024")
            navState.push(Screen.PayslipReplica)
        }
        settle()
        composeRule.onNodeWithText("${AppStrings.replicaOfficerPrefix}Typed Name").assertExists()
        composeRule.onNodeWithText("${AppStrings.replicaCdaPrefix}$TYPED_CDA").assertExists()
        composeRule.onNodeWithText("${AppStrings.replicaPanPrefix}$TYPED_PAN").assertExists()
    }

    private companion object {
        const val PDF_CDA = "00/000/000000X"
        const val TYPED_CDA = "99/999/999999Z"
        const val TYPED_PAN = "ABCPE1234F"
    }
}
