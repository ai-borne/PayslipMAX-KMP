package com.payslipmax.pdfparser.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

class PayslipCorrectionsTest {
    private fun sample(): ParsedPayslip =
        ParsedPayslip(
            file = "apr2024.pdf",
            year = 2024,
            monthNum = 4,
            monthName = "April",
            dateStr = "04/2024",
            officer = Officer("Officer Name", "00/000/000000X", "AB*****00C"),
            earnings = Earnings(basicPay = 132400.0, dearnessAllowance = 66200.0),
            deductions = Deductions(dsopSubscription = 40000.0, incomeTax = 25000.0),
            ledgerBalances = LedgerBalances(),
            summary = PayslipSummary(grossPay = 198600.0, totalDeductions = 65000.0, netRemittance = 133600.0),
            taxAndSavings = null,
            rawEarnings = mapOf("UNKWN" to 1200.0),
            rawDeductions = mapOf("RECOV" to 800.0),
            fieldConfidence = mapOf("basicPay" to 0.5f, "UNKWN" to 0.4f),
            needsReview = true,
        )

    @Test
    fun emptyCorrectionsReturnsSameInstance() {
        val payslip = sample()
        assertSame(payslip, payslip.applyCorrections(emptyMap()))
    }

    @Test
    fun correctsStandardizedEarningsField() {
        val corrected = sample().applyCorrections(mapOf("basicPay" to 132414.0))
        assertEquals(132414.0, corrected.earnings.basicPay)
        // unrelated fields untouched
        assertEquals(66200.0, corrected.earnings.dearnessAllowance)
    }

    @Test
    fun correctsStandardizedDeductionsField() {
        val corrected = sample().applyCorrections(mapOf("incomeTax" to 24000.0))
        assertEquals(24000.0, corrected.deductions.incomeTax)
    }

    @Test
    fun correctsRawEarningsAndDeductionsByLabel() {
        val corrected = sample().applyCorrections(mapOf("UNKWN" to 1500.0, "RECOV" to 900.0))
        assertEquals(1500.0, corrected.rawEarnings["UNKWN"])
        assertEquals(900.0, corrected.rawDeductions["RECOV"])
    }

    @Test
    fun unknownKeyIsIgnored() {
        val corrected = sample().applyCorrections(mapOf("notAField" to 999.0))
        assertTrue("notAField" !in corrected.rawEarnings)
        assertTrue("notAField" !in corrected.rawDeductions)
    }

    @Test
    fun doesNotMutateOriginalAndLeavesPrintedTotalsUntouched() {
        val original = sample()
        val corrected = original.applyCorrections(mapOf("basicPay" to 1.0))
        assertNotSame(original, corrected)
        assertEquals(132400.0, original.earnings.basicPay, "original must be unchanged")
        // Printed totals are authoritative and must not be recomputed by a line-item correction.
        assertEquals(original.summary, corrected.summary)
    }

    // --- A line the officer added (docs/Plan/17 P8) ---

    private val added = SingleCorrection("DEBX", "DEBX", 70.0, EntryCategory.DEDUCTION, CorrectionType.ADDED, null, "DEBX", 3L)

    private fun amount(
        amount: Double,
        type: CorrectionType = CorrectionType.EDITED,
    ) = SingleCorrection("DEBX", "DEBX", amount, EntryCategory.EARNING, type, 70.0, "DEBX", 0L)

    /** WHY: the printed payslip has no such line, so stored as an edit the officer's line would disappear. */
    @Test
    fun aNewAmountLeavesAnAddedLineAddedOnItsOwnSide() {
        val kept = amount(75.0).continuing(added)

        assertEquals(added.copy(amount = 75.0), kept)
        assertEquals(75.0, sample().applyCorrections(listOf(kept)).rawDeductions["DEBX"])
        assertTrue("DEBX" !in sample().applyCorrections(listOf(amount(75.0))).rawDeductions, "premise: as an edit it is lost")
    }

    @Test
    fun onlyAnAddedLineIsContinued() {
        val edit = amount(75.0)
        assertSame(edit, edit.continuing(null))
        assertSame(edit, edit.continuing(added.copy(type = CorrectionType.EDITED)))

        val deletion = amount(0.0, CorrectionType.DELETED)
        assertSame(deletion, deletion.continuing(added), "deleting an added line must stay a deletion")
    }

    @Test
    fun aDeletedLineIsTakenOffThePayslipAndRemembersWhatItWas() {
        val deleted = deletedLine("incomeTax", "ITAX", EntryCategory.DEDUCTION, 25_000.0)

        assertEquals(0.0, sample().applyCorrections(listOf(deleted)).deductions.incomeTax)
        assertEquals(25_000.0 to "ITAX", deleted.originalAmount to deleted.originalCodeHead)
    }
}
