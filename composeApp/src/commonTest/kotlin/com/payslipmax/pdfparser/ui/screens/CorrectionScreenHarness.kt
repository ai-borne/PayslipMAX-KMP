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
import com.payslipmax.pdfparser.Screen
import com.payslipmax.pdfparser.database.toCorrectionEntity
import com.payslipmax.pdfparser.database.toCorrectionList
import com.payslipmax.pdfparser.domain.SingleCorrection
import com.payslipmax.pdfparser.nav.AppNavState
import com.payslipmax.pdfparser.testing.SyntheticMonths
import com.payslipmax.pdfparser.ui.corrections.EndCorrectionsWithThePayslipPage
import com.payslipmax.pdfparser.ui.selectHistoryDetailPayslip
import com.payslipmax.pdfparser.ui.theme.AppStrings
import kotlinx.coroutines.runBlocking

/** The payslip page of one made-up month with an uncertain basic pay, and the taps an officer corrects it with (docs/Plan/17 P8). */
@OptIn(ExperimentalTestApi::class)
abstract class CorrectionScreenHarness : MonthScreenHarness() {
    protected val payslip = SyntheticMonths.payslip(2024, 8, dsopBalance = 2_200_000.0).copy(fieldConfidence = mapOf("basicPay" to 0.1f))
    protected val month = payslip.dateStr
    protected var leftThePage by mutableStateOf(false)
        private set
    protected val navState = AppNavState().apply { push(Screen.PayslipReplica) }

    protected fun onThePayslipPage(
        stored: List<SingleCorrection> = emptyList(),
        steps: ComposeUiTest.() -> Unit,
    ) = runComposeUiTest {
        if (stored.isNotEmpty()) runBlocking { dao.insertCorrection(stored.toCorrectionEntity(month)) }
        startAppWith(payslip)
        viewModel.selectHistoryDetailPayslip(month)
        openScreen {
            EndCorrectionsWithThePayslipPage(navState)
            if (!leftThePage) PayslipReplicaDetailScreen(viewModel = viewModel, onBack = { leftThePage = true })
        }
        waitForIdle()
        steps()
    }

    protected fun ComposeUiTest.tap(what: SemanticsMatcher) {
        onNode(what and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
    }

    protected fun ComposeUiTest.tap(text: String) = tap(hasText(text))

    protected fun ComposeUiTest.changeAmount(
        line: String,
        amount: String,
    ) {
        tap(line)
        onNodeWithText(AppStrings.correctionDialogAmountLabel).performTextReplacement(amount)
        tap(AppStrings.correctionSave)
    }

    protected fun ComposeUiTest.addLine(
        button: String,
        code: String,
        amount: String,
    ) {
        tap(button)
        onNodeWithText(AppStrings.correctionDialogCodeHeadLabel).performTextInput(code)
        onNodeWithText(AppStrings.correctionDialogAmountLabel).performTextInput(amount)
        tap(AppStrings.correctionDialogSaveDraft)
    }

    protected fun ComposeUiTest.isEditing() = isShown(AppStrings.correctionSessionApply)

    protected fun storedCorrections() = runBlocking { dao.getCorrectionByDate(month)?.toCorrectionList() }

    protected fun ComposeUiTest.fixBasicPay() {
        tap(hasContentDescription(AppStrings.correctionIndicatorDesc))
        onNodeWithText(AppStrings.correctionDialogAmountLabel).performTextReplacement("160000")
        tap(AppStrings.correctionSave)
    }
}
