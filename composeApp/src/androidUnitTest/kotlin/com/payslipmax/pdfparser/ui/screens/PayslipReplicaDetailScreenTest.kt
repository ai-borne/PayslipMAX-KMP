package com.payslipmax.pdfparser.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import com.payslipmax.pdfparser.Screen
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.domain.Deductions
import com.payslipmax.pdfparser.domain.Earnings
import com.payslipmax.pdfparser.domain.LedgerBalances
import com.payslipmax.pdfparser.domain.Officer
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.domain.PayslipSummary
import com.payslipmax.pdfparser.nav.AppNavState
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.ui.PayslipViewModel
import com.payslipmax.pdfparser.ui.corrections.CorrectionSessionViewModel
import com.payslipmax.pdfparser.ui.corrections.EndCorrectionsWithThePayslipPage
import com.payslipmax.pdfparser.ui.corrections.testCorrections
import com.payslipmax.pdfparser.ui.history.HistoryViewModel
import com.payslipmax.pdfparser.ui.history.testHistory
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
import org.robolectric.annotation.Config
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Proves the lifecycle guarantees Phase 2 adds ahead of the Phase 3 nav cutover: cleanup runs on
 * every exit path (not just save/cancel), and the visible back arrow shares the same mid-edit
 * two-step logic as system back (decision 4) — the fix for the latent cross-payslip correction bug.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PayslipReplicaDetailScreenTest {
    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeDao: FakePayslipDao
    private lateinit var fakeParser: FakePdfParser
    private lateinit var repository: PayslipRepository
    private lateinit var viewModel: PayslipViewModel
    private lateinit var preferences: PreferencesViewModel
    private lateinit var corrections: CorrectionSessionViewModel
    private lateinit var history: HistoryViewModel
    private val navState = AppNavState().apply { push(Screen.PayslipReplica) }

    private val testDateStr = "08/2024"

    private fun mockPayslip() =
        ParsedPayslip(
            file = "test.pdf",
            year = 2024,
            monthNum = 8,
            monthName = "August",
            dateStr = testDateStr,
            officer = Officer("Test Officer", "00/000/000000X", "AA****00A"),
            earnings = Earnings(basicPay = 100000.0),
            deductions = Deductions(),
            ledgerBalances = LedgerBalances(),
            summary = PayslipSummary(grossPay = 100000.0, totalDeductions = 20000.0, netRemittance = 80000.0),
            taxAndSavings = null,
        )

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeDao = FakePayslipDao()
        fakeParser = FakePdfParser()
        repository = PayslipRepository(fakeDao, fakeParser, Dispatchers.Unconfined)
        runBlocking { fakeDao.insertPayslip(mockPayslip().toEncryptedEntity()) }
        viewModel = testPayslipViewModel(repository, AppSettingsStore(fakeDao))
        preferences = testPreferences(fakeDao)
        corrections = viewModel.testCorrections()
        history = viewModel.testHistory(testDateStr)
        testDispatcher.scheduler.runCurrent()
    }

    private fun isEditing() = corrections.uiState.value.session != null

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
        try {
            org.koin.core.context.stopKoin()
        } catch (_: Exception) {
        }
    }

    /**
     * WHY: going off the screen is not leaving. A dark-mode switch takes the page off too, and the officer's typing must be there again after it.
     * Only when the page is no longer among the open pages (Back, a native swipe, another tab) do the edits end, so they can never reach another month.
     */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun testLeavingCompositionMidEditClearsEditSessionState() =
        runComposeUiTest {
            var mounted by mutableStateOf(true)
            setContent {
                EndCorrectionsWithThePayslipPage(navState, corrections)
                if (mounted) {
                    PayslipReplicaDetailScreen(viewModel = viewModel, preferences = preferences, corrections = corrections, history = history, onBack = {})
                }
            }
            testDispatcher.scheduler.runCurrent()

            onNodeWithText(AppStrings.replicaEditLabel).performClick()
            testDispatcher.scheduler.runCurrent()
            assertTrue(isEditing())

            mounted = false
            testDispatcher.scheduler.runCurrent()
            waitForIdle()
            assertTrue(isEditing(), "drawn anew, the page must find the edits")

            // Leave by a means other than the arrow/system back: the iPhone's swipe shortens the stack without asking the page.
            navState.truncateTo(0)
            waitForIdle()
            testDispatcher.scheduler.runCurrent()

            assertFalse(isEditing())
        }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun testBackArrowMidEditCancelsEditModeAndStaysOnScreen() =
        runComposeUiTest {
            var backInvoked = false
            setContent {
                PayslipReplicaDetailScreen(viewModel = viewModel, preferences = preferences, corrections = corrections, history = history, onBack = { backInvoked = true })
            }
            testDispatcher.scheduler.runCurrent()

            corrections.start(testDateStr)
            testDispatcher.scheduler.runCurrent()
            assertTrue(isEditing())

            onNodeWithContentDescription(AppStrings.btnBack).performClick()
            testDispatcher.scheduler.runCurrent()

            assertFalse(isEditing())
            assertFalse(backInvoked)
        }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun testBackArrowWhenNotEditingCallsOnBack() =
        runComposeUiTest {
            var backInvoked = false
            setContent {
                PayslipReplicaDetailScreen(viewModel = viewModel, preferences = preferences, corrections = corrections, history = history, onBack = { backInvoked = true })
            }
            testDispatcher.scheduler.runCurrent()

            onNodeWithContentDescription(AppStrings.btnBack).performClick()
            testDispatcher.scheduler.runCurrent()

            assertTrue(backInvoked)
        }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun testUnresolvedPayslipIdExitsWithoutCrashing() =
        runComposeUiTest {
            var backInvoked = false
            history.openPayslip("01/1999")
            setContent {
                PayslipReplicaDetailScreen(viewModel = viewModel, preferences = preferences, corrections = corrections, history = history, onBack = { backInvoked = true })
            }
            testDispatcher.scheduler.runCurrent()
            waitForIdle()

            assertTrue(backInvoked)
        }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun testReplicaDisplaysParsedOfficerDetailsWhenNoOverrides() =
        runComposeUiTest {
            setContent {
                PayslipReplicaDetailScreen(viewModel = viewModel, preferences = preferences, corrections = corrections, history = history, onBack = {})
            }
            testDispatcher.scheduler.runCurrent()
            waitForIdle()

            onNodeWithText("${AppStrings.replicaOfficerPrefix}Test Officer").assertIsDisplayed()
            onNodeWithText("${AppStrings.replicaCdaPrefix}00/000/000000X").assertIsDisplayed()
            onNodeWithText("${AppStrings.replicaPanPrefix}AA****00A").assertIsDisplayed()
        }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun testReplicaDisplaysProfileOverridesWhenConfigured() =
        runComposeUiTest {
            preferences.updateProfileOverrides("Col Vikram Batra", "99999/Z", "ABCDE1234F")
            testDispatcher.scheduler.runCurrent()

            setContent {
                PayslipReplicaDetailScreen(viewModel = viewModel, preferences = preferences, corrections = corrections, history = history, onBack = {})
            }
            testDispatcher.scheduler.runCurrent()
            waitForIdle()

            onNodeWithText("${AppStrings.replicaOfficerPrefix}Col Vikram Batra").assertIsDisplayed()
            onNodeWithText("${AppStrings.replicaCdaPrefix}99999/Z").assertIsDisplayed()
            onNodeWithText("${AppStrings.replicaPanPrefix}ABCDE1234F").assertIsDisplayed()
        }
}
