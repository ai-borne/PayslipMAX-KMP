package com.payslipmax.pdfparser.ui.screens

import androidx.compose.ui.test.*
import com.payslipmax.pdfparser.crypto.ContextHolder
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.domain.Deductions
import com.payslipmax.pdfparser.domain.Earnings
import com.payslipmax.pdfparser.domain.LedgerBalances
import com.payslipmax.pdfparser.domain.Officer
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.domain.PayslipSummary
import com.payslipmax.pdfparser.onboarding.AndroidOnboardingStorage
import com.payslipmax.pdfparser.rating.RatingPromptManager
import com.payslipmax.pdfparser.rating.RatingPromptStorage
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.ui.PayslipViewModel
import com.payslipmax.pdfparser.ui.onFilePicked
import com.payslipmax.pdfparser.ui.settings.PreferencesViewModel
import com.payslipmax.pdfparser.ui.settings.testPreferences
import com.payslipmax.pdfparser.ui.testPayslipViewModel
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
import kotlin.test.assertEquals

// Coachmark-specific coverage (fresh vs. already-seen state) lives in
// DashboardScreenCoachmarkUiTest.kt to keep this file within the 300-line budget.
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34]) // Run on API 34 to match local SDK compatibility
class DashboardScreenUiTest {
    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeDao: FakePayslipDao
    private lateinit var fakeParser: FakePdfParser
    private lateinit var repository: PayslipRepository
    private lateinit var viewModel: PayslipViewModel
    private lateinit var preferences: PreferencesViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeDao = FakePayslipDao()
        fakeParser = FakePdfParser()
        repository = PayslipRepository(fakeDao, fakeParser, testDispatcher)
        viewModel = testPayslipViewModel(repository, AppSettingsStore(fakeDao))
        preferences = testPreferences(fakeDao)
        // These tests aren't exercising onboarding — pre-seed the coachmark as already-seen so
        // DashboardScreen's default OnboardingManager() doesn't render it over the assertions below.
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

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun testLoadingState() =
        runComposeUiTest {
            setContent {
                DashboardScreen(viewModel = viewModel, preferences = preferences, onPickPdf = {})
            }

            // Verify the progress spinner (dashboard_loading tag) exists
            onNodeWithTag("dashboard_loading").assertExists()
            // Verify other states are not shown
            onNodeWithTag("dashboard_empty").assertDoesNotExist()
            onNodeWithTag("dashboard_populated").assertDoesNotExist()
        }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun testEmptyState() =
        runComposeUiTest {
            // Advance the scheduler to let the viewModel's init/loading coroutines run and finish
            testDispatcher.scheduler.runCurrent()

            setContent {
                DashboardScreen(viewModel = viewModel, preferences = preferences, onPickPdf = {})
            }

            // Verify the empty state placeholder (dashboard_empty tag) exists
            onNodeWithTag("dashboard_empty").assertExists()
            // Verify loading indicator is gone
            onNodeWithTag("dashboard_loading").assertDoesNotExist()
        }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun testTaxRateCardRoundsCleanlyWithoutTrailingDot() =
        runComposeUiTest {
            // grossPay == incomeTax makes the rate exactly 100.0 -- the old
            // `taxRate.toString().take(4)` truncation rendered this as "100.%".
            val payslip =
                ParsedPayslip(
                    file = "test.pdf",
                    year = 2026,
                    monthNum = 4,
                    monthName = "April",
                    dateStr = "04/2026",
                    officer = Officer("Test Officer", "00/000/000000X", "AA****00A"),
                    earnings = Earnings(basicPay = 500.0),
                    deductions = Deductions(incomeTax = 500.0),
                    ledgerBalances = LedgerBalances(),
                    summary = PayslipSummary(grossPay = 500.0, totalDeductions = 500.0, netRemittance = 0.0),
                    taxAndSavings = null,
                )
            runBlocking { fakeDao.insertPayslip(payslip.toEncryptedEntity()) }
            testDispatcher.scheduler.runCurrent()

            setContent {
                DashboardScreen(viewModel = viewModel, preferences = preferences, onPickPdf = {})
            }
            testDispatcher.scheduler.runCurrent()

            onNodeWithText("100.0%").assertExists()
            onNodeWithText("100.%").assertDoesNotExist()
        }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun testAllocationChartCardNotObscuredByUploadFab() =
        runComposeUiTest {
            val payslip =
                ParsedPayslip(
                    file = "test.pdf",
                    year = 2026,
                    monthNum = 4,
                    monthName = "April",
                    dateStr = "04/2026",
                    officer = Officer("Test Officer", "00/000/000000X", "AA****00A"),
                    earnings = Earnings(basicPay = 50000.0),
                    deductions = Deductions(incomeTax = 5000.0),
                    ledgerBalances = LedgerBalances(),
                    summary = PayslipSummary(grossPay = 60000.0, totalDeductions = 10000.0, netRemittance = 50000.0),
                    taxAndSavings = null,
                )
            runBlocking { fakeDao.insertPayslip(payslip.toEncryptedEntity()) }
            testDispatcher.scheduler.runCurrent()

            setContent {
                DashboardScreen(viewModel = viewModel, preferences = preferences, onPickPdf = {})
            }
            testDispatcher.scheduler.runCurrent()

            // Swipe to the true end of scroll -- not just far enough to bring the card into view --
            // so the trailing FAB-clearance space is actually scrolled past.
            onRoot().performTouchInput { swipeUp() }
            mainClock.advanceTimeBy(300)

            val cardBottom = onNodeWithTag("allocation_chart_card").getUnclippedBoundsInRoot().bottom
            val fabTop = onNodeWithTag("upload_fab").getUnclippedBoundsInRoot().top

            // The FAB is overlaid on top of the scrollable content, so the last card's bottom edge
            // must sit above the FAB's top edge once fully scrolled -- otherwise the FAB permanently
            // covers the bottom of the card's figures.
            assert(cardBottom <= fabTop) {
                "Expected allocation card bottom ($cardBottom) to be above the FAB top ($fabTop), but it overlaps"
            }
        }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun testMonthDropdownDisplaysMonthNameWhenPayslipSelected() =
        runComposeUiTest {
            val payslip =
                ParsedPayslip(
                    file = "test.pdf",
                    year = 2017,
                    monthNum = 3,
                    monthName = "March",
                    dateStr = "03/2017",
                    officer = Officer("Test Officer", "00/000/000000X", "AA****00A"),
                    earnings = Earnings(basicPay = 31590.0),
                    deductions = Deductions(incomeTax = 5000.0),
                    ledgerBalances = LedgerBalances(),
                    summary = PayslipSummary(grossPay = 111508.0, totalDeductions = 25944.0, netRemittance = 85564.0),
                    taxAndSavings = null,
                )
            runBlocking { fakeDao.insertPayslip(payslip.toEncryptedEntity()) }
            testDispatcher.scheduler.runCurrent()

            setContent {
                DashboardScreen(viewModel = viewModel, preferences = preferences, onPickPdf = {})
            }
            testDispatcher.scheduler.runCurrent()

            onNodeWithText("March").assertExists()
            onNodeWithText("2017").assertExists()
        }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun testRatingPromptFiresAfterSuccessSettlesNotBefore() =
        runComposeUiTest {
            val storage = FakeRatingPromptStorage(cleanSuccessCount = RatingPromptManager.FIRST_PROMPT_THRESHOLD - 1)
            val ratingViewModel = testPayslipViewModel(repository, AppSettingsStore(fakeDao), ratingPromptManager = RatingPromptManager(storage))
            var requestCount = 0
            ratingViewModel.reviewRequester = { requestCount++ }
            fakeParser.result =
                Result.success(
                    ParsedPayslip(
                        file = "test.pdf",
                        year = 2026,
                        monthNum = 4,
                        monthName = "April",
                        dateStr = "04/2026",
                        officer = Officer("Test Officer", "00/000/000000X", "AA****00A"),
                        earnings = Earnings(basicPay = 500.0),
                        deductions = Deductions(incomeTax = 500.0),
                        ledgerBalances = LedgerBalances(),
                        summary = PayslipSummary(grossPay = 500.0, totalDeductions = 500.0, netRemittance = 0.0),
                        taxAndSavings = null,
                    ),
                )
            testDispatcher.scheduler.runCurrent()

            setContent {
                DashboardScreen(viewModel = ratingViewModel, preferences = preferences, onPickPdf = {})
            }
            testDispatcher.scheduler.runCurrent()

            ratingViewModel.onFilePicked(byteArrayOf(0x25, 0x50, 0x44, 0x46), "payslip.pdf")
            testDispatcher.scheduler.runCurrent()

            // Success state is now rendered, but the settle delay hasn't elapsed yet.
            mainClock.advanceTimeBy(300)
            assertEquals(0, requestCount)

            // Past the ~600ms settle window, the prompt fires.
            mainClock.advanceTimeBy(500)
            assertEquals(1, requestCount)
        }

    private class FakeRatingPromptStorage(
        private var cleanSuccessCount: Int = 0,
        private var lastPromptTimestampMs: Long? = null,
        private var hasEverPrompted: Boolean = false,
    ) : RatingPromptStorage {
        override fun getCleanSuccessCount(): Int = cleanSuccessCount

        override fun saveCleanSuccessCount(count: Int) {
            cleanSuccessCount = count
        }

        override fun getLastPromptTimestampMs(): Long? = lastPromptTimestampMs

        override fun saveLastPromptTimestampMs(timestampMs: Long) {
            lastPromptTimestampMs = timestampMs
        }

        override fun getHasEverPrompted(): Boolean = hasEverPrompted

        override fun saveHasEverPrompted(hasPrompted: Boolean) {
            hasEverPrompted = hasPrompted
        }
    }
}
