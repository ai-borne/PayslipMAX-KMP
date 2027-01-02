package com.payslipmax.pdfparser.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import com.payslipmax.pdfparser.ui.shownMonth
import com.payslipmax.pdfparser.ui.theme.AppStrings
import com.payslipmax.pdfparser.ui.theme.CorrectionStrings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * WHY (docs/Plan/17 P8): what the payslip page says and keeps when storing is slow or fails. Run on Android by `CorrectionTroubleScreenTest` and on
 * Kotlin/Native by `CorrectionTroubleScreenIosTest`.
 */
@OptIn(ExperimentalTestApi::class)
abstract class CorrectionTroubleScreenContract : CorrectionScreenHarness() {
    /** WHY (owner, 2027-01-01): a full disk must not cost the officer what they typed, and the line that says so never shows a figure. */
    @Test
    fun aFailedApplyKeepsTheEditsAndCanBeTriedAgain() =
        onThePayslipPage {
            tap(AppStrings.replicaEditLabel)
            changeAmount("BPAY", "160000")
            correctionsDao.writingFailsWith = IllegalStateException("BPAY 160000")
            tap(AppStrings.correctionSessionApply)

            assertTrue(isEditing() && isShown(CorrectionStrings.saveFailed))
            assertTrue(isShown("${AppStrings.correctionSessionActivePrefix} (1)"))
            assertNull(storedCorrections())

            correctionsDao.writingFailsWith = null
            tap(AppStrings.correctionSessionApply)
            assertFalse(isEditing() || isShown(CorrectionStrings.saveFailed))
            assertEquals(160_000.0, viewModel.shownMonth?.earnings?.basicPay)
        }

    @Test
    fun aFailedFixOpensEditModeWithTheValueInPlace() =
        onThePayslipPage {
            correctionsDao.writingFailsWith = IllegalStateException("disk")
            fixBasicPay()
            assertTrue(isEditing() && isShown(CorrectionStrings.saveFailed))

            correctionsDao.writingFailsWith = null
            tap(AppStrings.correctionSessionApply)
            assertEquals(160_000.0, viewModel.shownMonth?.earnings?.basicPay)
        }

    @Test
    fun editingThatCannotOpenSaysSoAndCanBeTriedAgain() =
        onThePayslipPage {
            correctionsDao.readingFailsWith = IllegalStateException("disk")
            tap(AppStrings.replicaEditLabel)
            assertTrue(isShown(CorrectionStrings.openingFailed))
            assertFalse(isEditing())

            correctionsDao.readingFailsWith = null
            tap(AppStrings.replicaEditLabel)
            assertTrue(isEditing())
            assertFalse(isShown(CorrectionStrings.openingFailed))
        }

    /** WHY: the save may still fail, and then the edits are needed. So nothing on the page may drop them while it runs. */
    @Test
    fun whileApplyRunsNeitherTheButtonsNorBackDropTheEdits() =
        onThePayslipPage {
            tap(AppStrings.replicaEditLabel)
            changeAmount("BPAY", "160000")
            correctionsDao.holdWriting()
            tap(AppStrings.correctionSessionApply)

            onNode(hasText(AppStrings.correctionSessionApply) and hasClickAction()).assertIsNotEnabled()
            onNode(hasText(AppStrings.correctionSessionDiscard) and hasClickAction()).assertIsNotEnabled()
            tap(AppStrings.replicaCancelLabel)
            tap(hasContentDescription(AppStrings.btnBack))
            assertTrue(isEditing())
            assertFalse(leftThePage)

            correctionsDao.answer()
            waitForIdle()
            assertFalse(isEditing())
            assertEquals(160_000.0, viewModel.shownMonth?.earnings?.basicPay)
        }
}
