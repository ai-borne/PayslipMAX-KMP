package com.payslipmax.pdfparser.ui.theme

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * WHY: the manual prints some column captions as fill-in-the-blank ("….. reason for stoppage of ..."). The dots are the blank on paper;
 * on a floating field label they only look like a typo. Only the leading dots go; the words stay exactly as the manual prints them.
 */
class OrdersBankColumnLabelTest {
    private fun label(caption: String) = OrdersBankStrings.columnLabel(caption, required = true, manualPage = 7)

    @Test
    fun leadingDotsAndEllipsesAreDroppedAndTheWordsAreKept() {
        assertEquals("reason for stoppage of Transport Allowance", label("….. reason for stoppage of Transport Allowance"))
        assertEquals("(name of the Station)", label("... (name of the Station)"))
        assertEquals("(name of the Station)", label(".. … (name of the Station)"))
    }

    @Test
    fun dotsInsideOrAfterTheWordsAreLeftAlone() {
        assertEquals("Rank No. 5 ...", label("Rank No. 5 ..."))
        assertEquals("dd/mm/yyyy", label("dd/mm/yyyy"))
    }

    @Test
    fun aCaptionOfOnlyDotsCountsAsNoCaption() {
        assertEquals(LearnStrings.requiredNoCaption(7), label("….."))
        assertEquals("", OrdersBankStrings.columnLabel("...", required = false, manualPage = 7))
    }
}
