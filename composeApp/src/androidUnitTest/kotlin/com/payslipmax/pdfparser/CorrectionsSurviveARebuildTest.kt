package com.payslipmax.pdfparser

import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.payslipmax.pdfparser.database.toCorrectionList
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.testing.SyntheticMonths
import com.payslipmax.pdfparser.ui.theme.AppStrings
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * WHY (owner, 2027-01-01): a phone that turns dark at sunset builds the whole activity anew, and that used to throw away what the officer was
 * typing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CorrectionsSurviveARebuildTest : RealAppHarness() {
    @BeforeTest
    fun setUp() = runBlocking { dao.insertPayslip(SyntheticMonths.payslip(2024, 8, dsopBalance = 1_000_000.0).toEncryptedEntity()) }

    private fun startEditing() {
        openHistory()
        scrollListTo("August")
        tap("August")
        waitFor(AppStrings.replicaEditLabel)
        composeRule.onNodeWithText(AppStrings.replicaEditLabel).performScrollTo().performClick()
        waitFor(AppStrings.correctionSessionApply)
        press("BPAY")
        composeRule.onNodeWithText(AppStrings.correctionDialogAmountLabel).performTextReplacement("160000")
        tap(AppStrings.correctionSave)
        assertTrue(isShown(ONE_EDIT), "premise: one edit, not stored yet")
    }

    private fun stored() = runBlocking { dao.getCorrectionByDate("08/2024")?.toCorrectionList()?.single()?.amount }

    @Test
    fun withoutAPinTheEditsAreThereAfterADarkModeSwitchAndCanBeApplied() {
        launch()
        startEditing()

        activity.recreate()
        waitFor(ONE_EDIT)
        assertNull(stored(), "a rebuild stores nothing by itself")

        tap(AppStrings.correctionSessionApply)
        composeRule.waitUntil(WAIT_MS) { !isShown(AppStrings.correctionSessionApply) }
        assertEquals(160_000.0, stored())
        assertTrue(isShown(AppStrings.explorerHeader), "the payslip page stays")
    }

    /** WHY: the edits are pay figures. Behind the PIN they wait, and nothing of them or of the payslip may be drawn. */
    @Test
    fun withAPinTheEditsWaitUnseenBehindTheLock() {
        setPin()
        launch()
        typePin()
        startEditing()

        activity.recreate()
        waitFor(AppStrings.lockScreenTitle)
        assertFalse(isShown(ONE_EDIT) || isShown(AppStrings.explorerHeader) || isShown("BPAY"))

        typePin()
        waitFor(ONE_EDIT)
    }

    @Test
    fun backAfterTheSwitchEndsEditingFirstAndOnlyThenLeaves() {
        launch()
        startEditing()
        activity.recreate()
        waitFor(ONE_EDIT)

        pressBack()
        assertFalse(isShown(AppStrings.correctionSessionApply))
        assertTrue(isShown(AppStrings.explorerHeader), "the first Back only ends editing")

        pressBack()
        assertFalse(isShown(AppStrings.explorerHeader))
        assertNull(stored())
    }

    /** WHY: edits live as long as the page is open. An app opened afresh has no page open, so they must not wait for the next payslip. */
    @Test
    fun anAppOpenedAfreshHasNoEdits() {
        launch()
        startEditing()
        activity.close()

        launch()
        openHistory()
        scrollListTo("August")
        tap("August")

        waitFor(AppStrings.replicaEditLabel)
        assertFalse(isShown(AppStrings.correctionSessionApply))
        assertNull(stored())
    }

    private companion object {
        val ONE_EDIT = "${AppStrings.correctionSessionActivePrefix} (1)"
    }
}
