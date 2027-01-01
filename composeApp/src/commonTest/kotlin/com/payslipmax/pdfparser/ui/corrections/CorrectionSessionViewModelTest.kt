package com.payslipmax.pdfparser.ui.corrections

import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.domain.CorrectionType
import com.payslipmax.pdfparser.domain.EntryCategory
import com.payslipmax.pdfparser.domain.SingleCorrection
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** WHY (docs/Plan/17 P8): what the officer typed must end up in the month it was typed for, whole, or nowhere. */
class CorrectionSessionViewModelTest : CorrectionHarness() {
    // --- Opening ---

    @Test
    fun testStartSessionLoadsExistingCorrections() =
        runTest {
            storeCorrections(BASIC_PAY)

            corrections.start(AUGUST)

            assertEquals(mapOf("basicPay" to BASIC_PAY), state.editing(AUGUST)?.drafts)
            assertNull(state.editing(MAY), "no other page is in edit mode")
        }

    /** WHY (fault C3): edit mode used to turn on after the officer had left, with August's edits, ready to be saved to the next payslip opened. */
    @Test
    fun leavingBeforeTheCorrectionsAreReadOpensNothing() =
        runTest {
            storeCorrections(ADDED_EARNING)
            listOf(corrections::leave, corrections::cancel).forEach { goAway ->
                dao.holdReading()
                corrections.start(AUGUST)
                goAway()
                dao.answer()

                assertNull(session)
            }
            corrections.save()
            assertEquals(0, dao.writes)
        }

    @Test
    fun anotherPayslipOpenedMeanwhileGetsItsOwnCorrections() =
        runTest {
            storeCorrections(ADDED_EARNING)
            dao.holdReading()
            corrections.start(AUGUST)
            corrections.leave()
            corrections.start(MAY)
            dao.answer()

            corrections.edit(BASIC_PAY)
            corrections.save()

            assertEquals(listOf(BASIC_PAY), storedCorrections(MAY))
            assertEquals(listOf(ADDED_EARNING), storedCorrections(AUGUST))
        }

    /** WHY: two pages opened quickly one after the other. The draft of the first must neither block the second nor follow it. */
    @Test
    fun startingAnotherMonthLeavesTheFirstMonthsDraftBehind() =
        runTest {
            corrections.start(AUGUST)
            corrections.edit(BASIC_PAY)
            corrections.start(MAY)

            assertEquals(MAY, session?.month)
            assertEquals(emptyMap(), session?.drafts)
        }

    /** WHY: an edit taken before the stored ones are known would be overwritten by them, so there is no edit mode until then. */
    @Test
    fun nothingCanBeEditedBeforeTheCorrectionsAreRead() =
        runTest {
            storeCorrections(ADDED_EARNING)
            dao.holdReading()
            corrections.start(AUGUST)
            assertNull(session)
            corrections.edit(BASIC_PAY)
            dao.answer()

            assertEquals(mapOf("XTRA" to ADDED_EARNING), session?.drafts)
        }

    @Test
    fun startingAgainKeepsTheDraft() =
        runTest {
            corrections.start(AUGUST)
            corrections.edit(BASIC_PAY)
            corrections.start(AUGUST)
            assertEquals(mapOf("basicPay" to BASIC_PAY), session?.drafts)
        }

    /** WHY: opened without the stored corrections, the next Apply would overwrite them. */
    @Test
    fun editModeDoesNotOpenWhenTheCorrectionsCannotBeRead() =
        runTest {
            storeCorrections(ADDED_EARNING)
            dao.readingFailsWith = IllegalStateException("read")
            corrections.start(AUGUST)
            assertEquals(CorrectionUiState(hasOpeningFailed = true), state)

            dao.readingFailsWith = null
            corrections.start(AUGUST)
            assertEquals(mapOf("XTRA" to ADDED_EARNING), session?.drafts)
            assertFalse(state.hasOpeningFailed)
        }

    @Test
    fun aPayslipThatIsNotStoredCannotBeEdited() =
        runTest {
            corrections.start("01/1999")
            assertEquals(CorrectionUiState(), state)
        }

    // --- Editing ---

    @Test
    fun testUpdateDraftAccumulatesChanges() =
        runTest {
            corrections.start(AUGUST)
            corrections.edit(BASIC_PAY)
            corrections.edit(tax(11.0))

            assertEquals(mapOf("basicPay" to BASIC_PAY, "incomeTax" to tax(11.0)), session?.drafts)
            assertNull(storedCorrections(), "nothing is stored before the save")
        }

    @Test
    fun testCancelDiscardsDraftSession() =
        runTest {
            corrections.start(AUGUST)
            corrections.edit(BASIC_PAY)
            corrections.cancel()

            assertEquals(CorrectionUiState(), state)
            corrections.save()
            assertNull(storedCorrections())
        }

    /** WHY: deleting a line must leave a trace with its code and its printed amount; without one, Apply would store nothing and the line would return. */
    @Test
    fun aDeletedLineIsDraftedAsDeletedWithWhatItWas() =
        runTest {
            corrections.start(AUGUST)
            corrections.delete("militaryServicePay", "MSP", EntryCategory.EARNING, 15_500.0)

            val expected = SingleCorrection("militaryServicePay", "MSP", 0.0, EntryCategory.EARNING, CorrectionType.DELETED, 15_500.0, "MSP", 0L)
            assertEquals(mapOf("militaryServicePay" to expected), session?.drafts)
            assertEquals(15_500.0, shown()?.earnings?.militaryServicePay, "nothing is stored before the save")

            corrections.save()
            assertEquals(0.0, shown()?.earnings?.militaryServicePay)
        }

    /** WHY (faults C7 and C8): the page sends a changed amount as an edit. Kept as one, an added line matches nothing printed and is lost, or changes sides. */
    @Test
    fun anAddedLineStaysAddedOnItsOwnSideWhenItsAmountChanges() =
        runTest {
            storeCorrections(ADDED_EARNING)
            corrections.start(AUGUST)
            corrections.edit(ADDED_DEDUCTION)
            corrections.edit(ADDED_EARNING.copy(amount = 600.0, type = CorrectionType.EDITED, category = EntryCategory.DEDUCTION))
            corrections.edit(ADDED_DEDUCTION.copy(amount = 80.0, type = CorrectionType.EDITED, category = EntryCategory.EARNING))
            corrections.save()

            assertEquals(mapOf("XTRA" to 600.0), shown()?.rawEarnings)
            assertEquals(mapOf("DEBX" to 80.0), shown()?.rawDeductions)
        }

    @Test
    fun aStoredAddedLineCanBeDeletedAndTakenBack() =
        runTest {
            storeCorrections(ADDED_EARNING)
            corrections.start(AUGUST)
            corrections.delete("XTRA", "XTRA", EntryCategory.EARNING, 500.0)
            corrections.edit(ADDED_EARNING.copy(type = CorrectionType.EDITED))
            corrections.save()
            assertEquals(mapOf("XTRA" to 500.0), shown()?.rawEarnings)

            corrections.start(AUGUST)
            corrections.delete("XTRA", "XTRA", EntryCategory.EARNING, 500.0)
            corrections.save()
            assertEquals(emptyMap(), shown()?.rawEarnings)
        }

    // --- The payslip changes under the edit ---

    @Test
    fun deletingThePayslipEndsTheSession() =
        runTest {
            corrections.start(AUGUST)
            corrections.edit(BASIC_PAY)
            repository.deletePayslip(AUGUST)

            assertEquals(CorrectionUiState(), state)
            corrections.save()
            assertNull(storedCorrections(), "no corrections for a payslip that is gone")
        }

    @Test
    fun replacingThePayslipEndsTheSessionAndAnIdenticalOneDoesNot() =
        runTest {
            corrections.start(AUGUST)
            corrections.edit(BASIC_PAY)
            stored.insertPayslip(month(8).toEncryptedEntity())
            stored.insertPayslip(month(5, basicPay = 1.0).toEncryptedEntity())
            assertNotNull(session, "the same payslip again, or another month, changes nothing")

            stored.insertPayslip(month(8, basicPay = 99.0).toEncryptedEntity())
            assertNull(session)
        }

    /** WHY: the list needs a moment to notice. Apply pressed in between must not put the edits on the other payslip. */
    @Test
    fun applyWritesNothingOnAPayslipReplacedBeforeTheListNotices() =
        runTest {
            corrections.start(AUGUST)
            corrections.edit(BASIC_PAY)
            dao.holdReading() // the session asks the database before it gives up, and waits here
            stored.insertPayslip(month(8, basicPay = 99.0).toEncryptedEntity())
            corrections.save()
            dao.answer()

            assertEquals(0, dao.writes)
            assertNull(session)
        }

    /** WHY: after a save the list still shows the old figures for a moment. That is not a replaced payslip, and must not end the next edit. */
    @Test
    fun anEditStartedRightAfterASaveIsNotEndedWhenTheListCatchesUp() =
        runTest {
            repository.saveAllCorrections(AUGUST, listOf(BASIC_PAY))
            corrections.start(AUGUST)
            corrections.edit(tax(11.0))
            stored.insertPayslip(month(5, basicPay = 2.0).toEncryptedEntity()) // the list speaks again

            assertTrue(session?.drafts?.size == 2)
        }

    /** WHY: the watch over the saved payslip must end with its session. Still running, it takes the new figures for a replaced payslip. */
    @Test
    fun theWatchOfASavedSessionNeverStopsTheNextOneFromOpening() =
        runTest {
            corrections.start(AUGUST)
            corrections.edit(BASIC_PAY)
            dao.holdList()
            corrections.save()
            advanceTimeBy(2_100) // a slow phone: the page no longer waits for the list, so nothing has told the watch yet
            dao.holdWriting()
            corrections.fixOneField(AUGUST, tax(11.0))
            corrections.start(AUGUST) // Edit is tapped while the fix is being stored
            dao.holdReading()
            stored.insertPayslip(month(5, basicPay = 2.0).toEncryptedEntity()) // the list speaks, so whoever watches asks the busy database first
            dao.answerWriting()
            dao.answer()

            assertEquals(mapOf("basicPay" to BASIC_PAY, "incomeTax" to tax(11.0)), state.editing(AUGUST)?.drafts)
        }
}
