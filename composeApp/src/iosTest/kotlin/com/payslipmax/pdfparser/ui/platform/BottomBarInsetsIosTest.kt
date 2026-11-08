package com.payslipmax.pdfparser.ui.platform

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertTrue

class BottomBarInsetsIosTest {
    // Face ID iPhones reserve 34pt for the home indicator; the indicator itself reaches ~13pt up from the edge.
    private val homeIndicatorSafeArea = 34.dp
    private val homeIndicatorReach = 13.dp

    @Test
    fun trimShrinksTheBar() {
        assertTrue(IOS_TAB_BAR_INSET_TRIM > 0.dp, "a zero trim leaves the oversized 114pt bar")
    }

    @Test
    fun tabLabelsStayClearOfTheHomeIndicator() {
        // Tabs inside the indicator's reach clash with the swipe-home gesture, so the trim must leave that zone padded.
        assertTrue(homeIndicatorSafeArea - IOS_TAB_BAR_INSET_TRIM >= homeIndicatorReach)
    }
}
