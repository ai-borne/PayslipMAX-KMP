package com.payslipmax.pdfparser.utils

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * WHY: on iOS a share sheet presented from the key window died with the Compose sheet it was opened from. The behaviour is proven in the
 * real app by `ShareSheetWindowTests` (PayslipMaxTests), which CI does not run, so this source check keeps the cause out in CI too: one
 * presenter for every iOS share, and it never asks for the key window.
 */
class IosSharePresenterContractTest {
    private val iosMain = File("src/iosMain/kotlin")
    private val presenter = File(iosMain, "com/payslipmax/pdfparser/utils/IosSharePresenter.kt")

    @Test
    fun everyIosShareOpensThroughTheOnePresenter() {
        val opensSheet = (iosMain.walkTopDown() + File("../composeApp/src/iosMain/kotlin").walkTopDown()).filter { it.extension == "kt" && it.readText().contains("UIActivityViewController(") }

        assertEquals(listOf(presenter.name), opensSheet.map { it.name }.toList())
    }

    @Test
    fun theShareSheetGetsItsOwnWindowAndNeverTheKeyWindow() {
        val code = presenter.readText()

        assertFalse(Regex("""\bkeyWindow\b|isKeyWindow""").containsMatchIn(code), "the key window can be a Compose sheet's, which goes when that sheet closes")
        assertTrue(code.contains("UIWindow(windowScene = scene)"))
    }
}
