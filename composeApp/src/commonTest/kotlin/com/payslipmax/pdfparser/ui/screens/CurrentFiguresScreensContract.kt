package com.payslipmax.pdfparser.ui.screens

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.database.BackupRows
import com.payslipmax.pdfparser.database.PayslipPdfEntity
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.testing.SyntheticMonths
import com.payslipmax.pdfparser.ui.clearAllData
import com.payslipmax.pdfparser.ui.onFilePicked
import com.payslipmax.pdfparser.ui.reparseAllPayslips
import com.payslipmax.pdfparser.ui.theme.AppStrings
import com.payslipmax.pdfparser.ui.theme.AppStringsPremium
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * WHY (docs/Plan/17, B4): after a re-parse the officer saw the old figures, and after a Replace a month that no longer existed, on every
 * screen that follows the chosen month. Run on Android and on Kotlin/Native.
 */
@OptIn(ExperimentalTestApi::class)
abstract class CurrentFiguresScreensContract : MonthScreenHarness() {
    private val stored = SyntheticMonths.payslip(2024, 8, dsopBalance = 2_200_000.0)
    private val reparsed = SyntheticMonths.payslip(2024, 8, dsopBalance = 3_300_000.0)
    private val fromTheBackup = SyntheticMonths.payslip(2023, 5, dsopBalance = 1_100_000.0)

    private fun showsTheReparsedFigures(reader: MonthReader) =
        runComposeUiTest {
            runBlocking { dao.insertPayslipPdf(PayslipPdfEntity(stored.dateStr, byteArrayOf(1))) }
            startAppWith(stored)
            open(reader)
            assertShows(reader, stored)
            parser.result = Result.success(reparsed)

            viewModel.reparseAllPayslips("pw") {}

            assertShows(reader, reparsed)
        }

    private fun showsAMonthOfTheRestoredBackup(reader: MonthReader) =
        runComposeUiTest {
            startAppWith(stored)
            open(reader)
            assertShows(reader, stored)

            runBlocking { dao.replaceWithBackup(BackupRows(listOf(fromTheBackup.toEncryptedEntity()), emptyList()), AppSettingsEntity()) }

            assertShows(reader, fromTheBackup)
        }

    @Test
    fun theDashboardShowsTheReparsedFigures() = showsTheReparsedFigures(MonthReader.DASHBOARD)

    @Test
    fun theDsopPlannerShowsTheReparsedFigures() = showsTheReparsedFigures(MonthReader.DSOP_PLANNER)

    @Test
    fun theRetirementCalculatorsShowTheReparsedFigures() = showsTheReparsedFigures(MonthReader.RETIREMENT_CALCULATORS)

    @Test
    fun theDashboardShowsARestoredMonth() = showsAMonthOfTheRestoredBackup(MonthReader.DASHBOARD)

    @Test
    fun theTaxPlannerShowsARestoredMonth() = showsAMonthOfTheRestoredBackup(MonthReader.TAX_PLANNER)

    @Test
    fun theDsopPlannerShowsARestoredMonth() = showsAMonthOfTheRestoredBackup(MonthReader.DSOP_PLANNER)

    @Test
    fun theRetirementCalculatorsShowARestoredMonth() = showsAMonthOfTheRestoredBackup(MonthReader.RETIREMENT_CALCULATORS)

    @Test
    fun insightsShowARestoredMonth() = showsAMonthOfTheRestoredBackup(MonthReader.INSIGHTS)

    private fun isEmptyAfterAWipeAndThenShowsTheNextImport(
        reader: MonthReader,
        emptyLine: String,
    ) = runComposeUiTest {
        startAppWith(stored)
        open(reader)
        assertShows(reader, stored)

        viewModel.clearAllData()
        waitForIdle()
        assertTrue(isShown(emptyLine))
        reader.textsFor(stored).forEach { assertFalse(isShown(it), "$reader still shows a wiped payslip") }

        parser.result = Result.success(fromTheBackup)
        viewModel.onFilePicked(byteArrayOf(0x25, 0x50, 0x44, 0x46), "payslip.pdf")
        assertShows(reader, fromTheBackup)
    }

    @Test
    fun theDashboardIsEmptyAfterAWipe() = isEmptyAfterAWipeAndThenShowsTheNextImport(MonthReader.DASHBOARD, AppStrings.dashboardEmptyStateTitle)

    @Test
    fun theTaxPlannerIsEmptyAfterAWipe() =
        isEmptyAfterAWipeAndThenShowsTheNextImport(MonthReader.TAX_PLANNER, AppStringsPremium.taxPlanningNoProjections)

    @Test
    fun insightsAreEmptyAfterAWipe() = isEmptyAfterAWipeAndThenShowsTheNextImport(MonthReader.INSIGHTS, AppStrings.insightsEmptyState)

    @Test
    fun historyIsEmptyAfterAWipeAndThenShowsTheNextImport() =
        runComposeUiTest {
            startAppWith(stored)
            openScreen { HistoryScreen(viewModel, onOpenPdf = { _, _ -> }, onNavigateToInsights = {}) }
            waitForIdle()
            assertTrue(isShown(stored.monthName))

            viewModel.clearAllData()
            waitForIdle()
            assertTrue(isShown(AppStrings.historyEmptyState) && !isShown(stored.monthName))

            parser.result = Result.success(fromTheBackup)
            viewModel.onFilePicked(byteArrayOf(0x25, 0x50, 0x44, 0x46), "payslip.pdf")
            waitForIdle()
            assertTrue(isShown(fromTheBackup.monthName))
        }
}
