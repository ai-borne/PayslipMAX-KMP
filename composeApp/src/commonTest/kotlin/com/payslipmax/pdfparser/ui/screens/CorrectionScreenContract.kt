package com.payslipmax.pdfparser.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performSemanticsAction
import com.payslipmax.pdfparser.domain.CorrectionType
import com.payslipmax.pdfparser.domain.EntryCategory
import com.payslipmax.pdfparser.domain.SingleCorrection
import com.payslipmax.pdfparser.ui.shownMonth
import com.payslipmax.pdfparser.ui.theme.AppStrings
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
abstract class CorrectionScreenContract : CorrectionScreenHarness() {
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
            fixBasicPay()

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

    /** WHY: an added line is on no printed payslip, so only its draft knows its side. Changed before Apply, it used to end up on the other side. */
    @Test
    fun anAddedLineChangedBeforeApplyStaysOnItsSide() =
        onThePayslipPage {
            tap(AppStrings.replicaEditLabel)
            addLine(ADD_EARNING, "XTRA", "500")
            addLine(ADD_DEDUCTION, "DEBX", "70")
            changeAmount("XTRA", "510")
            changeAmount("DEBX", "75")
            tap(AppStrings.correctionSessionApply)

            assertEquals(mapOf("XTRA" to 510.0), viewModel.shownMonth?.rawEarnings)
            assertEquals(mapOf("DEBX" to 75.0), viewModel.shownMonth?.rawDeductions)
        }

    /** WHY: stored as an edit, the line would match no line of the payslip and be gone from every screen (register item 38). */
    @Test
    fun anAddedLineChangedInALaterSessionIsStillThere() =
        onThePayslipPage {
            tap(AppStrings.replicaEditLabel)
            addLine(ADD_EARNING, "XTRA", "500")
            tap(AppStrings.correctionSessionApply)
            tap(AppStrings.replicaEditLabel)
            changeAmount("XTRA", "650")
            tap(AppStrings.correctionSessionApply)

            assertEquals(mapOf("XTRA" to 650.0), viewModel.shownMonth?.rawEarnings)
            assertTrue(isShown("XTRA"))
        }

    @Test
    fun aFixedFieldKeepsTheLinesAddedEarlier() =
        onThePayslipPage {
            tap(AppStrings.replicaEditLabel)
            addLine(ADD_DEDUCTION, "DEBX", "70")
            tap(AppStrings.correctionSessionApply)
            fixBasicPay()

            assertEquals(mapOf("DEBX" to 70.0), viewModel.shownMonth?.rawDeductions)
            assertEquals(160_000.0, viewModel.shownMonth?.earnings?.basicPay)
        }

    /** WHY: the iPhone's own Back shortens the list of open pages and asks the page nothing. Edits left alive would wait for the next payslip. */
    @Test
    fun aPageTakenOffFromOutsideTakesItsEditsAlong() =
        onThePayslipPage {
            tap(AppStrings.replicaEditLabel)
            changeAmount("BPAY", "160000")

            navState.truncateTo(0)
            waitForIdle()

            assertFalse(isEditing())
            assertNull(storedCorrections())
        }

    private companion object {
        const val ADD_EARNING = "+ Add Earning"
        const val ADD_DEDUCTION = "+ Add Deduction"
    }
}
