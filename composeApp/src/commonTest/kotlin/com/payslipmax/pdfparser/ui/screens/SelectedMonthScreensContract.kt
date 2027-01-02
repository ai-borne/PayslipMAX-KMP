package com.payslipmax.pdfparser.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.runComposeUiTest
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.testing.SyntheticMonths
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * WHY (docs/Plan/17 P7): the officer chooses a month once and every screen must answer for that month. Two screens on different months would
 * show a tax plan for one payslip beside the pay of another. Run on Android by `SelectedMonthScreensTest`, on Kotlin/Native by
 * `SelectedMonthScreensIosTest`.
 */
@OptIn(ExperimentalTestApi::class)
abstract class SelectedMonthScreensContract : MonthScreenHarness() {
    private val older = SyntheticMonths.payslip(2023, 5, dsopBalance = 1_300_000.0)
    private val middle = SyntheticMonths.payslip(2023, 11, dsopBalance = 1_500_000.0)
    private val latest = SyntheticMonths.payslip(2024, 8, dsopBalance = 2_200_000.0)

    /** Opened on the latest month, then on a month chosen while the screen is open, then after that month is deleted. */
    private fun followsTheChosenMonth(reader: MonthReader) =
        runComposeUiTest {
            startAppWith(older, middle, latest)
            open(reader)
            assertShows(reader, latest)

            viewModel.selectByYearMonth(2023, 11)
            assertShows(reader, middle)

            viewModel.deletePayslip(middle.dateStr)
            assertShows(reader, latest)
        }

    @Test
    fun theDashboardFollowsTheChosenMonth() = followsTheChosenMonth(MonthReader.DASHBOARD)

    @Test
    fun theTaxPlannerFollowsTheChosenMonth() = followsTheChosenMonth(MonthReader.TAX_PLANNER)

    @Test
    fun theDsopPlannerFollowsTheChosenMonth() = followsTheChosenMonth(MonthReader.DSOP_PLANNER)

    @Test
    fun theRetirementCalculatorsFollowTheChosenMonth() = followsTheChosenMonth(MonthReader.RETIREMENT_CALCULATORS)

    @Test
    fun insightsFollowTheChosenMonth() = followsTheChosenMonth(MonthReader.INSIGHTS)

    /** Pay Audit has a month picker of its own: it follows the app only when it opens. */
    @Test
    fun payAuditOpensOnTheChosenMonthAndThenKeepsItsOwn() =
        runComposeUiTest {
            startAppWith(older, middle, latest)
            viewModel.selectByYearMonth(2023, 11)
            open(MonthReader.PAY_AUDIT)
            assertShows(MonthReader.PAY_AUDIT, middle)

            viewModel.selectByYearMonth(2023, 5)
            assertShows(MonthReader.PAY_AUDIT, middle)
        }

    /** The payslip page shows the payslip that was tapped in History, whatever month the rest of the app is on. */
    @Test
    fun thePayslipPageShowsTheOpenedPayslipNotTheChosenMonth() =
        runComposeUiTest {
            startAppWith(older, latest)
            history.openPayslip(older.dateStr)
            openScreen { PayslipReplicaDetailScreen(viewModel = viewModel, onBack = {}) }
            waitForIdle()

            assertTrue(isShown("₹${formatVal(older.summary.netRemittance)}"))
            assertFalse(isShown("₹${formatVal(latest.summary.netRemittance)}"))
        }

    /** WHY (docs/Plan/17 P9): on the iPhone the page is a screen of its own, so it can only learn from the shared model what History opened. */
    @Test
    fun thePayslipTappedInHistoryIsTheOneItsPageShows() =
        runComposeUiTest {
            startAppWith(older, latest)
            history.toggleYear(older.year)
            var isPageOpen by mutableStateOf(false)
            openScreen {
                if (isPageOpen) {
                    PayslipReplicaDetailScreen(viewModel = viewModel, onBack = { isPageOpen = false })
                } else {
                    HistoryScreen(viewModel = viewModel, onOpenPdf = { _, _ -> }, onNavigateToInsights = {}, onOpenPayslipDetail = { isPageOpen = true })
                }
            }
            waitForIdle()
            onNode(hasScrollToIndexAction()).performScrollToNode(hasText(netPay(older)))
            onNodeWithText(netPay(older)).performClick()
            waitForIdle()

            assertTrue(isPageOpen)
            assertTrue(isShown("₹${formatVal(older.summary.netRemittance)}"))
        }

    /** History lists the stored payslips; when its newest year is deleted, the next one opens by itself. */
    @Test
    fun historyFollowsTheListAndOpensTheNewestYearLeft() =
        runComposeUiTest {
            startAppWith(older, latest)
            openScreen { HistoryScreen(viewModel = viewModel, onOpenPdf = { _, _ -> }, onNavigateToInsights = {}) }
            waitForIdle()
            assertTrue(isShown(netPay(latest)))
            assertFalse(isShown(netPay(older)), "an older year starts closed")

            viewModel.deletePayslip(latest.dateStr)
            waitForIdle()

            assertFalse(isShown(netPay(latest)))
            assertTrue(isShown(netPay(older)))
        }

    private fun netPay(payslip: ParsedPayslip) = "₹${formatAmount(payslip.summary.netRemittance)}"
}
