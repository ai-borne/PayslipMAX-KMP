package com.payslipmax.pdfparser.ui.corrections

import com.payslipmax.pdfparser.domain.deletedLine
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** WHY (docs/Plan/17 P8): a save must finish once, whatever is tapped meanwhile, and a failed one must not cost the officer the edits. */
class CorrectionSavingTest : CorrectionHarness() {
    private fun editAugust() {
        corrections.start(AUGUST)
        corrections.edit(BASIC_PAY)
    }

    private suspend fun ledgerBasicPay(month: String = AUGUST) = stored.getLedgerRecordByDate(month)?.basicPay

    @Test
    fun testSaveSessionCommitsAndRefreshes() =
        runTest {
            editAugust()
            corrections.save()

            assertEquals(CorrectionUiState(), state)
            assertEquals(listOf(BASIC_PAY), storedCorrections())
            assertEquals(160_000.0, shown()?.earnings?.basicPay)
        }

    // --- Tapping while it runs ---

    /** WHY (fault C4): a second Apply, after the first had emptied the draft, stored an empty list and wiped the month. */
    @Test
    fun applyTwiceStoresOnce() =
        runTest {
            editAugust()
            dao.holdWriting()
            corrections.save()
            corrections.save()
            dao.answer()
            corrections.save()

            assertEquals(1, dao.writes)
            assertEquals(listOf(BASIC_PAY), storedCorrections())
        }

    /** WHY: here the payslip looks the same after the first save, so the check for a replaced payslip would not stop a second one. */
    @Test
    fun applyTwiceStoresOnceAlsoWhenNoFigureChanges() =
        runTest {
            storeCorrections(LOST_LINE)
            corrections.start(AUGUST)
            dao.holdWriting()
            repeat(2) { corrections.save() }
            dao.answer()

            assertEquals(1, dao.writes)
        }

    @Test
    fun whileASaveRunsTheDraftNeitherChangesNorGoesAway() =
        runTest {
            editAugust()
            dao.holdWriting()
            corrections.save()
            assertTrue(session?.isSaving == true)

            corrections.edit(tax(11.0))
            corrections.cancel()
            corrections.start(MAY)
            assertEquals(mapOf("basicPay" to BASIC_PAY), session?.drafts)

            dao.answer()
            assertEquals(CorrectionUiState(), state)
        }

    @Test
    fun leavingWhileASaveRunsStillStoresIt() =
        runTest {
            editAugust()
            dao.holdWriting()
            corrections.save()
            corrections.leave()
            assertNull(session)
            dao.answer()

            assertEquals(1, dao.writes)
            assertEquals(listOf(BASIC_PAY), storedCorrections())
            assertEquals(160_000.0, ledgerBasicPay())
        }

    // --- One field, outside edit mode ---

    @Test
    fun testApplyCorrectionUpdatesSelectedAndListedPayslip() =
        runTest {
            corrections.fixOneField(AUGUST, BASIC_PAY)

            assertEquals(160_000.0, shown()?.earnings?.basicPay)
            assertEquals(160_000.0, store.state.value.selected?.earnings?.basicPay)
            assertEquals(CorrectionUiState(), state)
        }

    /** WHY (fault C2): the old fix rewrote the whole month as plain edits: every added line vanished, and every other row lost something. */
    @Test
    fun fixingOneFieldLeavesEveryOtherRowAsItWas() =
        runTest {
            val deleted = deletedLine("militaryServicePay", "MSP", com.payslipmax.pdfparser.domain.EntryCategory.EARNING, 15_500.0)
            val others = listOf(ADDED_EARNING, ADDED_DEDUCTION, BASIC_PAY, LOST_LINE, deleted)
            storeCorrections(*others.toTypedArray())

            corrections.fixOneField(AUGUST, tax(11.0))

            assertEquals(others + tax(11.0), storedCorrections())
            assertEquals(mapOf("XTRA" to 500.0), shown()?.rawEarnings)
            assertEquals(mapOf("DEBX" to 70.0), shown()?.rawDeductions)
        }

    /** WHY (owner, 2027-01-01, register item 38): the row is all that is left of a line lost earlier. No way of saving may touch it. */
    @Test
    fun theRowOfALineLostEarlierSurvivesEveryWayOfSaving() =
        runTest {
            storeCorrections(LOST_LINE)
            corrections.start(AUGUST)
            corrections.save()
            editAugust()
            corrections.save()
            corrections.fixOneField(AUGUST, tax(11.0))
            corrections.start(AUGUST)
            corrections.delete("militaryServicePay", "MSP", com.payslipmax.pdfparser.domain.EntryCategory.EARNING, 15_500.0)
            corrections.save()

            assertEquals(4, dao.writes, "premise: the month was stored four times")
            assertEquals(LOST_LINE, storedCorrections()?.first())
        }

    @Test
    fun aRunningFixIsNotAnEditMode() =
        runTest {
            dao.holdWriting()
            corrections.fixOneField(AUGUST, tax(11.0))
            assertNull(state.editing(AUGUST))
        }

    /** WHY: read a moment too early, edit mode would not know the fix, and Apply would undo it. */
    @Test
    fun editModeOpenedWhileAFixIsStoredContainsIt() =
        runTest {
            dao.holdWriting()
            corrections.fixOneField(AUGUST, tax(11.0))
            corrections.start(AUGUST)
            dao.answer()

            assertEquals(mapOf("incomeTax" to tax(11.0)), state.editing(AUGUST)?.drafts)
        }

    // --- The page after a save ---

    /** WHY: closed a moment earlier, the page would show the old amount again, as if Apply had done nothing. */
    @Test
    fun editModeClosesOnlyWhenThePageHasTheNewFigures() =
        runTest {
            editAugust()
            dao.holdList()
            corrections.save()
            assertTrue(session?.isSaving == true && shown()?.earnings?.basicPay == 150_000.0)

            dao.answer()
            assertNull(session)
            assertEquals(160_000.0, shown()?.earnings?.basicPay)
        }

    /** WHY: the edits are stored by then. A list that cannot be read must not keep the page shut for good. */
    @Test
    fun aListThatNeverCatchesUpHoldsEditModeOpenForTwoSecondsOnly() =
        runTest {
            editAugust()
            dao.holdList()
            corrections.save()
            advanceTimeBy(1_900)
            assertTrue(session?.isSaving == true)

            advanceTimeBy(200)
            assertEquals(CorrectionUiState(), state)
            assertEquals(listOf(BASIC_PAY), storedCorrections())
        }

    // --- The audit history ---

    /** WHY: the ledger feeds Pay Audit, so it must follow the values the officer sees (Q6: also after a one-field fix). */
    @Test
    fun savingACorrectionRefreshesThatMonthsLedgerRow() =
        runTest {
            assertEquals(150_000.0, ledgerBasicPay(), "premise")
            editAugust()
            corrections.save()
            assertEquals(160_000.0, ledgerBasicPay())

            corrections.fixOneField(MAY, BASIC_PAY)
            assertEquals(160_000.0, ledgerBasicPay(MAY))
        }
}
