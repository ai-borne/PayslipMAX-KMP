package com.payslipmax.pdfparser.ui.theme

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The bold in "How it works" is found through the label, so the label must always sit inside its own line (or the bold silently vanishes). */
class OrdersBankHubStepTest {
    @Test
    fun `each step line is bulleted and holds its own label`() {
        listOf(1, 2).forEach { n ->
            val label = OrdersBankStrings.hubStepLabel(n)!!
            assertTrue(OrdersBankStrings.hubStep(n).startsWith("${GuideStrings.bullet} $label : "), "step $n line: bullet, label, colon")
        }
        assertEquals("Step I", OrdersBankStrings.hubStepLabel(1))
        assertEquals("Step II", OrdersBankStrings.hubStepLabel(2))
    }

    @Test
    fun `the retirement line has no label and no bullet`() {
        assertNull(OrdersBankStrings.hubStepLabel(3))
        assertFalse(OrdersBankStrings.hubStep(3).startsWith(GuideStrings.bullet))
    }

    @Test
    fun `the hub tile subtitle uses the shared row arrow`() {
        assertTrue(LearnStrings.hubTileSubtitle.contains(AppStrings.rowArrow))
    }
}
