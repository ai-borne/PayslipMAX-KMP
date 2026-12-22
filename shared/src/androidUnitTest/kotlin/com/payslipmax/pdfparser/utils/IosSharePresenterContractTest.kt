package com.payslipmax.pdfparser.utils

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * WHY: on iOS a share sheet presented from the key window died with the Compose sheet it was opened from. The behaviour is proven in the
 * real app by `ShareSheetWindowTests` (PayslipMaxTests), which CI does not run, so this source check keeps the cause out in CI too: one
 * presenter for every iOS share, and it never asks for the key window. The PDF preview (History > View Original, Swift) opens through the
 * same [OwnWindow] and never falls back to the key window either.
 */
class IosSharePresenterContractTest {
    private val iosMain = File("src/iosMain/kotlin")
    private val presenter = File(iosMain, "com/payslipmax/pdfparser/utils/IosSharePresenter.kt")
    private val ownWindow = File(iosMain, "com/payslipmax/pdfparser/utils/OwnWindow.kt")
    private val pdfPreview = File("../iosApp/iosApp/PdfPreviewPresenter.swift")

    @Test
    fun everyIosShareOpensThroughTheOnePresenter() {
        val opensSheet = (iosMain.walkTopDown() + File("../composeApp/src/iosMain/kotlin").walkTopDown()).filter { it.extension == "kt" && it.readText().contains("UIActivityViewController(") }

        assertEquals(listOf(presenter.name), opensSheet.map { it.name }.toList())
    }

    @Test
    fun theShareSheetGetsItsOwnWindowAndNeverTheKeyWindow() {
        val code = presenter.readText() + ownWindow.readText()

        assertFalse(Regex("""\bkeyWindow\b|isKeyWindow""").containsMatchIn(code), "the key window can be a Compose sheet's, which goes when that sheet closes")
        assertTrue(ownWindow.readText().contains("UIWindow(windowScene = scene)"))
        assertTrue(presenter.readText().contains("openOwnWindowIn("), "the share sheet must open through OwnWindow")
    }

    @Test
    fun thePdfPreviewOpensInTheSameOwnWindowNotFromTheKeyWindow() {
        val code = pdfPreview.readText()

        assertTrue(code.contains("openOwnWindow()"), "the preview must open through OwnWindow")
        assertFalse(Regex("""topViewController|keyWindow|isKeyWindow""").containsMatchIn(code), "the key window can be a Compose sheet's, which goes when that sheet closes")
    }
}
