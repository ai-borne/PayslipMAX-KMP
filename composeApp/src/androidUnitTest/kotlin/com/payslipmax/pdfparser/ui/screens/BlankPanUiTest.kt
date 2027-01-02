package com.payslipmax.pdfparser.ui.screens

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import com.payslipmax.pdfparser.crypto.ContextHolder
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.domain.LEGACY_UNREAD_PAN
import com.payslipmax.pdfparser.domain.Officer
import com.payslipmax.pdfparser.onboarding.AndroidOnboardingStorage
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.SyntheticLeaveAccumulation
import com.payslipmax.pdfparser.ui.PayslipViewModel
import com.payslipmax.pdfparser.ui.corrections.testCorrections
import com.payslipmax.pdfparser.ui.selectHistoryDetailPayslip
import com.payslipmax.pdfparser.ui.settings.PreferencesViewModel
import com.payslipmax.pdfparser.ui.settings.testPreferences
import com.payslipmax.pdfparser.ui.testPayslipViewModel
import com.payslipmax.pdfparser.ui.theme.AppStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

/** What the two screens that print the officer's PAN show when a payslip has none (docs/Plan/17 P1b). */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BlankPanUiTest {
    private val testDispatcher = StandardTestDispatcher()
    private val dao = FakePayslipDao()
    private lateinit var viewModel: PayslipViewModel
    private lateinit var preferences: PreferencesViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        ContextHolder.context = RuntimeEnvironment.getApplication()
        AndroidOnboardingStorage().saveHasSeenUploadCoachmark(true)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
        ContextHolder.context = null
        try {
            org.koin.core.context.stopKoin()
        } catch (_: Exception) {
        }
    }

    private fun store(pan: String) {
        val payslip = SyntheticLeaveAccumulation.payslip(2024, 8).copy(officer = Officer("Test Officer", CDA, pan))
        runBlocking { dao.insertPayslip(payslip.toEncryptedEntity()) }
        viewModel = testPayslipViewModel(PayslipRepository(dao, FakePdfParser(), Dispatchers.Unconfined), AppSettingsStore(dao))
        preferences = testPreferences(dao)
        testDispatcher.scheduler.runCurrent()
    }

    private fun ComposeUiTest.showDashboard() {
        setContent { DashboardScreen(viewModel = viewModel, preferences = preferences, onPickPdf = {}) }
        testDispatcher.scheduler.runCurrent()
        onNodeWithText("${AppStrings.cdaInfoLabel}: $CDA").assertExists()
    }

    private fun ComposeUiTest.showPayslip() {
        viewModel.selectHistoryDetailPayslip("08/2024")
        setContent { PayslipReplicaDetailScreen(viewModel = viewModel, preferences = preferences, corrections = viewModel.testCorrections(), onBack = {}) }
        testDispatcher.scheduler.runCurrent()
        onNodeWithText("${AppStrings.replicaCdaPrefix}$CDA").assertExists()
    }

    private fun ComposeUiTest.assertPanLine(text: String?) {
        val lines = onAllNodesWithText(AppStrings.replicaPanPrefix.trim(), substring = true).fetchSemanticsNodes().size
        if (text == null) check(lines == 0) { "a payslip with no PAN must not show a PAN line" } else onNodeWithText("${AppStrings.replicaPanPrefix}$text").assertExists()
    }

    @Test
    fun dashboardWithNoPanHidesThePanLine() =
        runComposeUiTest {
            store(pan = "")
            showDashboard()
            assertPanLine(null)
        }

    @Test
    fun payslipWithNoPanHidesThePanLine() =
        runComposeUiTest {
            store(pan = "")
            showPayslip()
            assertPanLine(null)
        }

    @Test
    fun neitherScreenShowsTheOldStandIn() {
        runComposeUiTest {
            store(pan = LEGACY_UNREAD_PAN)
            showDashboard()
            assertPanLine(null)
        }
        runComposeUiTest {
            showPayslip()
            assertPanLine(null)
        }
    }

    @Test
    fun aReadPanAndATypedPanAreShown() {
        runComposeUiTest {
            store(pan = "AB*****34F")
            showDashboard()
            assertPanLine("AB*****34F")
        }
        runComposeUiTest {
            preferences.updateProfileOverrides("Test Officer", CDA, "ABCPE1234F")
            testDispatcher.scheduler.runCurrent()
            showPayslip()
            assertPanLine("ABCPE1234F")
        }
    }

    private companion object {
        const val CDA = "00/000/000000X"
    }
}
