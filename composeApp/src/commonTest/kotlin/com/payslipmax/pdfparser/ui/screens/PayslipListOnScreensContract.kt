package com.payslipmax.pdfparser.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.crypto.Secret
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.repository.PayslipStore
import com.payslipmax.pdfparser.testing.SyntheticMonths
import com.payslipmax.pdfparser.testing.WatchedPayslipsDao
import com.payslipmax.pdfparser.ui.backup.BackupViewModelHarness.Companion.PASSWORD
import com.payslipmax.pdfparser.ui.history.HistoryViewModel
import com.payslipmax.pdfparser.ui.theme.AppStrings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * WHY (docs/Plan/17 P7): "not read yet" must never look like "no payslips". On Android by `PayslipListOnScreensTest`, on Kotlin/Native by
 * `PayslipListOnScreensIosTest`.
 */
@OptIn(ExperimentalTestApi::class)
abstract class PayslipListOnScreensContract : MonthScreenHarness() {
    private val august2024 = SyntheticMonths.payslip(2024, 8, dsopBalance = 2_200_000.0)
    private val may2024 = SyntheticMonths.payslip(2024, 5, dsopBalance = 2_000_000.0)

    private fun saysNothingBeforeTheListIsRead(
        emptyLine: String,
        screen: @Composable () -> Unit,
    ) = runComposeUiTest {
        watched.holdBack()
        startAppWith()
        openScreen(screen)
        waitForIdle()
        assertFalse(isShown(emptyLine), "the list has not been read yet")

        watched.answer()
        waitForIdle()
        assertTrue(isShown(emptyLine), "premise: this is the line for no payslips")
    }

    @Test
    fun theDashboardWaitsForTheList() = saysNothingBeforeTheListIsRead(AppStrings.dashboardEmptyStateTitle) { DashboardScreen(viewModel, onPickPdf = {}) }

    @Test
    fun historyWaitsForTheList() =
        saysNothingBeforeTheListIsRead(AppStrings.historyEmptyState) { HistoryScreen(viewModel, onOpenPdf = { _, _ -> }, onNavigateToInsights = {}) }

    @Test
    fun insightsWaitForTheList() = saysNothingBeforeTheListIsRead(AppStrings.insightsEmptyState) { InsightsScreen(viewModel, onNavigateTo = {}) }

    /** WHY (docs/Plan/17 P9): with every year still closed the list is too short for the place the officer left it at, so that would be lost. */
    @Test
    fun historyDrawsNoListBeforeItsYearsAreKnown() =
        runComposeUiTest {
            startAppWith(august2024)
            val later = WatchedPayslipsDao(dao).apply { holdBack() }
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
            val slowHistory = HistoryViewModel(PayslipStore(PayslipRepository(later, parser, Dispatchers.Unconfined), scope))
            openScreen { HistoryScreen(viewModel, onOpenPdf = { _, _ -> }, onNavigateToInsights = {}, history = slowHistory) }
            waitForIdle()
            assertFalse(isShown("2024"))

            later.answer()
            waitForIdle()
            assertTrue(isShown("2024") && isShown(august2024.monthName))
            slowHistory.viewModelScope.cancel()
            scope.cancel()
        }

    /** Owner decision Q2. The line is fixed: what the failure says can hold a path or a row. */
    @Test
    fun aFailedReadSaysSoOnTheDashboardInsteadOfNoPayslips() =
        runComposeUiTest {
            watched.failOnceWith(IllegalStateException("/data/made/up/path ABCDE1234F"))
            startAppWith(august2024)
            openScreen { DashboardScreen(viewModel, onPickPdf = {}) }
            waitForIdle()

            onNodeWithText(AppStrings.errorLoadPayslipsFailed).assertExists()
            onNodeWithTag("dashboard_loading").assertExists()
            onNodeWithTag("dashboard_empty").assertDoesNotExist()

            watched.answer()
            mainClock.advanceTimeBy(1_001) // the pause before it tries again
            waitForIdle()
            onNodeWithTag("dashboard_populated").assertExists("it tries again by itself")
            onNodeWithText(AppStrings.errorLoadPayslipsFailed).assertDoesNotExist()
        }

    /** WHY: a month can come or go while the chosen one stays, and then nothing else on the Dashboard changes. */
    @Test
    fun theMonthPickerOffersAMonthThatArrivesWhileTheChosenOneStays() =
        runComposeUiTest {
            startAppWith(august2024)
            openScreen { DashboardScreen(viewModel, onPickPdf = {}) }
            waitForIdle()

            runBlocking { dao.insertPayslip(may2024.toEncryptedEntity()) }
            waitForIdle()
            onNodeWithText(august2024.monthName).performClick()
            waitForIdle()

            assertTrue(isShown(may2024.monthName))
        }

    /**
     * WHY: on a phone that looks empty, Restore has one button, and it replaces everything. Asked before the list is read, a full phone looked
     * empty, so one tap would have deleted its payslips without a warning.
     */
    @Test
    fun restoreOffersNoChoiceUntilItKnowsWhatIsOnThePhone() =
        runComposeUiTest {
            runBlocking {
                backup.seedPayslip("08/2024")
                backup.viewModel.restore(backup.pickedBackupOfTheDevice(), Secret.of(PASSWORD))
                backup.repository.clearAll()
            }
            watched.holdBack()
            startAppWith(august2024)
            openScreen { DataManagementSection(viewModel, onUpgradePrompt = {}, onPickBackup = {}) }
            waitForIdle()
            onNodeWithTag(RestoreCancelButtonTag).assertExists("premise: the preview is open")
            onNodeWithTag(RestoreConfirmButtonTag).assertDoesNotExist()
            assertFalse(isShown(AppStrings.settingsRestoreReplaceBtn))

            watched.answer()
            waitForIdle()
            assertTrue(isShown(AppStrings.settingsRestoreExistingTitle))
            onNodeWithTag(RestoreConfirmButtonTag).assertDoesNotExist()
        }
}
