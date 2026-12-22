package com.payslipmax.pdfparser.utils

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * WHY: a share deletes its private file (a card image, an order page, a backup) when told the sheet is done. With no scene to show a
 * sheet in, silence would leave that file behind. The sheet itself needs the real app: `ShareSheetWindowTests` in `PayslipMaxTests`.
 */
class IosSharePresenterTest {
    @Test
    fun withNoSceneTheCallerIsToldTheShareIsOverExactlyOnce() {
        var done = 0

        presentIosShare(listOf("text"), onDone = { done++ }, scene = null)

        assertEquals(1, done)
    }
}
