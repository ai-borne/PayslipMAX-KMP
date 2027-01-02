package com.payslipmax.pdfparser.ui.corrections

import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.domain.SingleCorrection
import com.payslipmax.pdfparser.repository.FinancialIntelligenceRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** WHY (fault C5, owner 2027-01-01): a full disk must cost the officer neither what they typed nor what was stored before. */
class CorrectionFailuresTest : CorrectionHarness() {
    private fun editAugust() {
        corrections.start(AUGUST)
        corrections.edit(BASIC_PAY)
    }

    /** WHY: with the page gone, an edit mode that comes back would hold the iPhone's swipe on every other page. */
    @Test
    fun aSaveThatFailsAfterLeavingBringsNothingBack() =
        runTest {
            listOf({ editAugust().also { corrections.save() } }, { corrections.fixOneField(AUGUST, BASIC_PAY) }).forEach { saveSomething ->
                dao.holdWriting()
                dao.writingFailsWith = IllegalStateException("disk")
                saveSomething()
                corrections.leave()
                dao.answer()

                assertEquals(CorrectionUiState(), state)
            }
        }

    /** WHY (fault C5, owner 2027-01-01): the edits stay, with one fixed message, and Apply can be pressed again. */
    @Test
    fun aFailedSaveKeepsTheEditsForAnotherTry() =
        runTest {
            editAugust()
            dao.writingFailsWith = IllegalStateException("disk")
            corrections.save()

            val kept = state.editing(AUGUST)
            assertEquals(mapOf("basicPay" to BASIC_PAY), kept?.drafts)
            assertTrue(kept?.hasSaveFailed == true && !kept.isSaving)

            dao.writingFailsWith = null
            corrections.edit(tax(11.0))
            corrections.save()
            assertEquals(listOf(BASIC_PAY, tax(11.0)), storedCorrections())
            assertEquals(CorrectionUiState(), state)
        }

    @Test
    fun theMessageGoesWhileApplyIsTriedAgain() =
        runTest {
            editAugust()
            dao.writingFailsWith = IllegalStateException("disk")
            corrections.save()
            dao.holdWriting()
            corrections.save()
            assertFalse(session!!.hasSaveFailed)
            dao.answer()
            assertTrue(session!!.hasSaveFailed)
        }

    @Test
    fun aPayslipDeletedAfterAFailedSaveStillEndsTheSession() =
        runTest {
            corrections.fixOneField(AUGUST, BASIC_PAY.also { dao.writingFailsWith = IllegalStateException("disk") })
            assertTrue(session?.isEditing == true, "premise")
            repository.deletePayslip(AUGUST)
            assertNull(session)
        }

    @Test
    fun aFailedFixOpensEditModeWithTheValueInPlace() =
        runTest {
            storeCorrections(ADDED_EARNING)
            dao.writingFailsWith = IllegalStateException("disk")
            corrections.fixOneField(AUGUST, tax(11.0))

            val kept = state.editing(AUGUST)
            assertEquals(mapOf("XTRA" to ADDED_EARNING, "incomeTax" to tax(11.0)), kept?.drafts)
            assertTrue(kept?.hasSaveFailed == true)

            dao.writingFailsWith = null
            corrections.save()
            assertEquals(listOf(ADDED_EARNING, tax(11.0)), storedCorrections())
        }

    @Test
    fun aFixWritesNothingWhenTheStoredCorrectionsCannotBeRead() =
        runTest {
            storeCorrections(ADDED_EARNING)
            dao.readingFailsWith = IllegalStateException("read")
            corrections.fixOneField(AUGUST, tax(11.0))

            assertEquals(CorrectionUiState(hasOpeningFailed = true), state)
            assertEquals(listOf(ADDED_EARNING), storedCorrections())
        }

    /** WHY: the officer tapped Edit before the fix was stored. If it then fails, the value is on screen and the opening edit mode must not wipe it. */
    @Test
    fun aFixThatFailsWhileEditModeIsOpeningKeepsItsValue() =
        runTest {
            dao.holdWriting()
            dao.writingFailsWith = IllegalStateException("disk")
            corrections.fixOneField(AUGUST, tax(11.0))
            corrections.start(AUGUST)
            dao.answer()

            assertEquals(mapOf("incomeTax" to tax(11.0)), state.editing(AUGUST)?.drafts)
            assertTrue(session!!.hasSaveFailed)
        }

    @Test
    fun aFailingRefreshNeverFailsTheCorrectionSave() =
        runTest {
            open(
                object : FinancialIntelligenceRepository(dao, Dispatchers.Unconfined) {
                    override suspend fun rebuildAuditHistory(payslips: List<ParsedPayslip>): Unit = error("boom")
                },
            )
            editAugust()
            corrections.save()

            assertEquals(listOf<SingleCorrection>(BASIC_PAY), storedCorrections())
            assertEquals(CorrectionUiState(), state)
        }
}
