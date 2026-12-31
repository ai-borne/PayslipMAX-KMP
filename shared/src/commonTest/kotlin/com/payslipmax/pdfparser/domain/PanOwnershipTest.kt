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
        for (pdf in listOf("", "   ", UNREAD_PAN_PLACEHOLDER, "Principal", "ABCPE1234", "ABCPE1234FX", "AB1234567C")) {
            assertEquals(PanCheck.PDF_PAN_UNREADABLE, check(pdf, FULL), pdf)
        }
    }

    @Test
    fun withoutAKnownPanNothingCanMatch() {
        assertEquals(PanCheck.NO_KNOWN_PAN, check(FULL))
        assertEquals(PanCheck.NO_KNOWN_PAN, check(FULL, "", "Principal"))
        assertEquals(PanCheck.NO_KNOWN_PAN, check(UNREAD_PAN_PLACEHOLDER, UNREAD_PAN_PLACEHOLDER))
    }

    @Test
    fun storedPayslipsOfTwoOfficersMatchNeither() {
        assertEquals(PanCheck.MISMATCH, check(FULL, FULL, OTHER))
        assertEquals(PanCheck.MISMATCH, check(OTHER, FULL, OTHER))
    }

    @Test
    fun storedMonthsWithoutAPanAreIgnored() {
        assertEquals(PanCheck.MATCH, check(MASKED, UNREAD_PAN_PLACEHOLDER, MASKED, ""))
    }

    /** Ties the placeholder to the parser: if the two drift apart, two unreadable payslips would match each other. */
    @Test
    fun theParsersFallbackPanIsNeverUsable() {
        val unread = parseOfficer("STATEMENT OF ACCOUNT FOR 04/2026", 4, 2026).pan
        assertEquals(UNREAD_PAN_PLACEHOLDER, unread)
        assertFalse(PanOwnership.isUsable(unread))
        assertTrue(PanOwnership.isUsable(MASKED))
    }

    private companion object {
        const val FULL = "ABCPE1234F"
        const val MASKED = "AB*****34F"
        const val OTHER = "XYZPQ9876K"
    }
}
