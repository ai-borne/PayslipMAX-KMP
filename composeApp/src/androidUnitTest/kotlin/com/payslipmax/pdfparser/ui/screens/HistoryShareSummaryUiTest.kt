package com.payslipmax.pdfparser.ui.screens

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.domain.Deductions
import com.payslipmax.pdfparser.domain.Earnings
import com.payslipmax.pdfparser.domain.LedgerBalances
import com.payslipmax.pdfparser.domain.Officer
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.domain.PayslipSummary
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.ui.FakeFinancialIntelligenceRepository
import com.payslipmax.pdfparser.ui.PayslipViewModel
import com.payslipmax.pdfparser.ui.history.testHistory
import com.payslipmax.pdfparser.ui.testPayslipViewModel
import com.payslipmax.pdfparser.ui.theme.AppStrings
import com.payslipmax.pdfparser.ui.theme.HistoryShareStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * History > Share Summary used to do nothing on both platforms: the screen's callback defaulted to `{}` and no caller passed one. This drives
 * the real gesture (long-press the row, then the sheet's row) with only the platform share replaced, so a missing connection fails here.
 * Native graphics and a tall screen, as the other sheet tests use: without them a tap on the sheet's rows lands nowhere.
 */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h2400dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HistoryShareSummaryUiTest {
    private val testDispatcher = StandardTestDispatcher()
    private val fakeDao = FakePayslipDao()
    private lateinit var viewModel: PayslipViewModel

    private val payslip =
        ParsedPayslip(
            file = "test.pdf",
            year = 2024,
            monthNum = 8,
            monthName = "August",
            dateStr = "08/2024",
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
        val repository = PayslipRepository(fakeDao, FakePdfParser(), Dispatchers.Unconfined)
        viewModel = testPayslipViewModel(repository, AppSettingsStore(fakeDao), FakeFinancialIntelligenceRepository(fakeDao))
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
        try {
            org.koin.core.context.stopKoin()
        } catch (_: Exception) {
        }
    }

    @Test
    fun shareSummaryHandsTheSummaryToThePlatformShare() =
        runComposeUiTest {
            runBlocking { fakeDao.insertPayslip(payslip.toEncryptedEntity()) }
            testDispatcher.scheduler.runCurrent()
            val shared = mutableListOf<Pair<String, String>>()
            val history = viewModel.testHistory()
            setContent {
                HistoryScreen(
                    viewModel = viewModel,
                    history = history,
                    onOpenPdf = { _, _ -> },
                    onNavigateToInsights = {},
                    onShareText = { text, title -> shared += text to title },
                )
            }
            testDispatcher.scheduler.runCurrent()

            onNodeWithText("August").performTouchInput { longClick() }
            waitForIdle()
            onNodeWithText(AppStrings.historyActionShareSummary).performClick()
            waitForIdle()

            assertEquals(1, shared.size, "one tap shares once")
            assertEquals(HistoryShareSummary.text(payslip), shared.single().first)
            assertEquals(HistoryShareStrings.chooserTitle, shared.single().second)
        }
}
