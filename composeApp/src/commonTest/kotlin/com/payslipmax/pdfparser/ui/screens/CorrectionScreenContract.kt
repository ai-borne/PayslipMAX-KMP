package com.payslipmax.pdfparser.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import com.payslipmax.pdfparser.database.toCorrectionEntity
import com.payslipmax.pdfparser.database.toCorrectionList
import com.payslipmax.pdfparser.domain.CorrectionType
import com.payslipmax.pdfparser.domain.EntryCategory
import com.payslipmax.pdfparser.domain.SingleCorrection
import com.payslipmax.pdfparser.testing.SyntheticMonths
import com.payslipmax.pdfparser.ui.selectHistoryDetailPayslip
import com.payslipmax.pdfparser.ui.shownMonth
import com.payslipmax.pdfparser.ui.theme.AppStrings
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * WHY (docs/Plan/17 P8): correcting a payslip, as the officer does it with taps. The payslip page is the only place to do it, and the figures
 * saved here feed every other screen. Run on Android by `CorrectionScreenTest` and on Kotlin/Native by `CorrectionScreenIosTest`.
 */
@OptIn(ExperimentalTestApi::class)
abstract class CorrectionScreenContract : MonthScreenHarness() {
    private val payslip = SyntheticMonths.payslip(2024, 8, dsopBalance = 2_200_000.0).copy(fieldConfidence = mapOf("basicPay" to 0.1f))
    private val month = payslip.dateStr
    private var leftThePage by mutableStateOf(false)

    private fun onThePayslipPage(
        stored: List<SingleCorrection> = emptyList(),
        steps: ComposeUiTest.() -> Unit,
    ) = runComposeUiTest {
        if (stored.isNotEmpty()) runBlocking { dao.insertCorrection(stored.toCorrectionEntity(month)) }
        startAppWith(payslip)
        viewModel.selectHistoryDetailPayslip(month)
        openScreen { if (!leftThePage) PayslipReplicaDetailScreen(viewModel = viewModel, onBack = { leftThePage = true }) }
        waitForIdle()
        steps()
    }

    private fun ComposeUiTest.tap(what: SemanticsMatcher) {
        onNode(what and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
    }

    private fun ComposeUiTest.tap(text: String) = tap(hasText(text))

    private fun ComposeUiTest.changeAmount(
        line: String,
        amount: String,
    ) {
        tap(line)
        onNodeWithText(AppStrings.correctionDialogAmountLabel).performTextReplacement(amount)
        tap(AppStrings.correctionSave)
    }

    private fun ComposeUiTest.addLine(
        button: String,
        code: String,
        amount: String,
    ) {
        tap(button)
        onNodeWithText(AppStrings.correctionDialogCodeHeadLabel).performTextInput(code)
        onNodeWithText(AppStrings.correctionDialogAmountLabel).performTextInput(amount)
        tap(AppStrings.correctionDialogSaveDraft)
    }

    private fun ComposeUiTest.isEditing() = isShown(AppStrings.correctionSessionApply)

    private fun storedCorrections() = runBlocking { dao.getCorrectionByDate(month)?.toCorrectionList() }

    @Test
    fun aChangedAmountIsStoredOnlyWhenApplied() =
        onThePayslipPage {
            tap(AppStrings.replicaEditLabel)
            changeAmount("BPAY", "160000")
            assertNull(storedCorrections(), "nothing is stored before Apply")

            tap(AppStrings.correctionSessionApply)

            assertFalse(isEditing())
            assertEquals(160_000.0, viewModel.shownMonth?.earnings?.basicPay)
        }

    @Test
    fun addedLinesAreStoredOnTheirOwnSide() =
        onThePayslipPage {
            tap(AppStrings.replicaEditLabel)
            addLine(ADD_EARNING, "XTRA", "500")
            addLine(ADD_DEDUCTION, "DEBX", "70")
            tap(AppStrings.correctionSessionApply)

            assertEquals(mapOf("XTRA" to 500.0), viewModel.shownMonth?.rawEarnings)
            assertEquals(mapOf("DEBX" to 70.0), viewModel.shownMonth?.rawDeductions)
        }

    @Test
    fun aDeletedLineIsGoneAfterApply() =
        onThePayslipPage {
            tap(AppStrings.replicaEditLabel)
            tap("MSP")
            onNode(hasText(AppStrings.correctionDialogDeleteOption)).assertExists()
            // The second of the two radio buttons: change the value, or delete the line.
            onAllNodes(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Selected))[1].performSemanticsAction(SemanticsActions.OnClick)
            tap(AppStrings.correctionSave)
            tap(AppStrings.correctionSessionApply)

            assertEquals(0.0, viewModel.shownMonth?.earnings?.militaryServicePay)
            assertFalse(isShown("MSP"))
        }

    @Test
    fun discardDropsTheEdits() = edited { tap(AppStrings.correctionSessionDiscard) }

    @Test
    fun cancelAtTheTopDropsTheEdits() = edited { tap(AppStrings.replicaCancelLabel) }

    @Test
    fun backDropsTheEditsAndStaysThenLeaves() =
        edited {
            tap(hasContentDescription(AppStrings.btnBack))
            assertFalse(leftThePage, "the first Back only ends editing")
        }

    /** Ends editing with [ending]; the payslip page stays, nothing is stored, and the next editing starts empty. Then Back leaves. */
    private fun edited(ending: ComposeUiTest.() -> Unit) =
        onThePayslipPage {
            tap(AppStrings.replicaEditLabel)
            changeAmount("BPAY", "160000")
            ending()

            assertFalse(isEditing())
            assertNull(storedCorrections())
            tap(AppStrings.replicaEditLabel)
            assertTrue(isShown("${AppStrings.correctionSessionActivePrefix} (0)"))
            tap(hasContentDescription(AppStrings.btnBack))
            tap(hasContentDescription(AppStrings.btnBack))
            assertTrue(leftThePage)
        }

    /** One uncertain field, put right without edit mode. */
    @Test
    fun aFieldFixedOutsideEditModeIsStoredAtOnce() =
        onThePayslipPage {
            tap(hasContentDescription(AppStrings.correctionIndicatorDesc))
            onNodeWithText(AppStrings.correctionDialogAmountLabel).performTextReplacement("160000")
            tap(AppStrings.correctionSave)

            assertFalse(isEditing())
            assertEquals(160_000.0, viewModel.shownMonth?.earnings?.basicPay)
        }

    /**
     * WHY (owner, 2027-01-01): an older fault turned some added lines into rows that no longer match any line of the payslip. Such a line is lost
     * from the screen, but its row still says what the officer once typed. Saving the month again must leave it exactly as it is.
     */
    @Test
    fun theRowOfALineLostEarlierIsKeptWhenTheMonthIsSavedAgain() {
        val lost = SingleCorrection("LOSTX", "LOSTX", 500.0, EntryCategory.DEDUCTION, CorrectionType.EDITED, null, null, 0L)
        onThePayslipPage(stored = listOf(lost)) {
            assertFalse(isShown("LOSTX"), "premise: no screen shows it")
            tap(AppStrings.replicaEditLabel)
            changeAmount("BPAY", "160000")
            tap(AppStrings.correctionSessionApply)

            assertEquals(160_000.0, viewModel.shownMonth?.earnings?.basicPay, "premise: the month was saved again")
            assertEquals(lost, storedCorrections()?.first { it.fieldKey == "LOSTX" })
        }
    }

    @Test
    fun thePageClosesWhenItsPayslipIsDeleted() =
        onThePayslipPage {
            viewModel.deletePayslip(month)
            waitForIdle()
            assertTrue(leftThePage)
        }

    private companion object {
        const val ADD_EARNING = "+ Add Earning"
        const val ADD_DEDUCTION = "+ Add Deduction"
    }
}
