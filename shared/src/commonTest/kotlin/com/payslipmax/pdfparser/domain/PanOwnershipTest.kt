package com.payslipmax.pdfparser.domain

import com.payslipmax.pdfparser.parser.parseOfficer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The PIN can be removed on a [PanCheck.MATCH] only, so every doubtful case here must be something else. */
class PanOwnershipTest {
    private fun check(
        pdf: String,
        vararg known: String,
    ) = PanOwnership.check(pdf, known.toList())

    @Test
    fun sameOfficerMatchesFullOrMaskedInAnyCase() {
        assertEquals(PanCheck.MATCH, check(FULL, FULL))
        assertEquals(PanCheck.MATCH, check(MASKED, FULL))
        assertEquals(PanCheck.MATCH, check(FULL, MASKED))
        assertEquals(PanCheck.MATCH, check(MASKED, MASKED))
        assertEquals(PanCheck.MATCH, check(" abcpe1234f ", "ABCPE 1234 F"))
    }

    @Test
    fun oneDifferentReadableCharacterIsAnotherOfficer() {
        assertEquals(PanCheck.MISMATCH, check("AB*****35F", FULL))
        assertEquals(PanCheck.MISMATCH, check("ABCPE1234G", FULL))
        assertEquals(PanCheck.MISMATCH, check("AC*****34F", MASKED))
    }

    @Test
    fun aMaskThatHidesTooMuchProvesNothing() {
        assertEquals(PanCheck.MISMATCH, check("**********", FULL))
        assertEquals(PanCheck.MISMATCH, check("******234F", FULL))
        assertEquals(PanCheck.MISMATCH, check("ABCPE*****", "*****1234F"))
    }

    @Test
    fun aPdfWithoutARealPanIsUnreadable() {
        for (pdf in listOf("", "   ", "Principal", "ABCPE1234", "ABCPE1234FX", "AB1234567C")) {
            assertEquals(PanCheck.PDF_PAN_UNREADABLE, check(pdf, FULL), pdf)
        }
    }

    @Test
    fun withoutAKnownPanNothingCanMatch() {
        assertEquals(PanCheck.NO_KNOWN_PAN, check(FULL))
        assertEquals(PanCheck.NO_KNOWN_PAN, check(FULL, "", "Principal"))
        assertEquals(PanCheck.NO_KNOWN_PAN, check("", ""))
    }

    @Test
    fun storedPayslipsOfTwoOfficersMatchNeither() {
        assertEquals(PanCheck.MISMATCH, check(FULL, FULL, OTHER))
        assertEquals(PanCheck.MISMATCH, check(OTHER, FULL, OTHER))
    }

    @Test
    fun storedMonthsWithoutAPanAreIgnored() {
        assertEquals(PanCheck.MATCH, check(MASKED, "", MASKED, ""))
    }

    /** A PAN the parser cannot read must stay blank: any value in its place could be some officer's real masked PAN. */
    @Test
    fun aPanTheParserCannotReadIsBlankAndNeverUsable() {
        val unread = parseOfficer("STATEMENT OF ACCOUNT FOR 04/2026", 4, 2026).pan
        assertEquals("", unread)
        assertFalse(PanOwnership.isUsable(unread))
        assertTrue(PanOwnership.isUsable(MASKED))
    }

    /** The old stand-in is some officer's real masked PAN, so when a PDF prints it, it is that officer's and proves what any PAN proves. */
    @Test
    fun aPrintedPanEqualToTheOldStandInIsRead() {
        val printed = parseOfficer("PAN No: $LEGACY_UNREAD_PAN", 4, 2026).pan
        assertEquals(LEGACY_UNREAD_PAN, printed)
        assertEquals(PanCheck.MATCH, check(printed, LEGACY_UNREAD_PAN.replace("*****", "CPE12")))
        assertEquals(PanCheck.MISMATCH, check(printed, FULL))
    }

    private companion object {
        const val FULL = "ABCPE1234F"
        const val MASKED = "AB*****34F"
        const val OTHER = "XYZPQ9876K"
    }
}
