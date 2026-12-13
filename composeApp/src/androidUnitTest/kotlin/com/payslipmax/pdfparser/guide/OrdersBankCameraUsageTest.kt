package com.payslipmax.pdfparser.guide

import com.payslipmax.pdfparser.ui.theme.GuideShareImageStrings
import com.payslipmax.pdfparser.ui.theme.OrderStrings
import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * WHY: Apple requires the camera prompt's text in Info.plist, so it is the one Orders Bank string that cannot come from [OrderStrings] at
 * run time. A test keeps the two the same, so the prompt the officer reads is the copy the owner reviewed. The plist asks for one more
 * permission only: add-only Photos access for Save Image in the share sheet (plan 25, Phase 6), which iOS needs or it closes the app on
 * that tap. Nothing else: no read access to Photos (pages are never read from Photos, and the app adds nothing to it by itself),
 * microphone, location or contacts.
 */
class OrdersBankCameraUsageTest {
    private val plist = File("../iosApp/iosApp/Info.plist")

    private fun value(key: String): String? =
        Regex("<key>$key</key>\\s*<string>(.*?)</string>", RegexOption.DOT_MATCHES_ALL).find(plist.readText())?.groupValues?.get(1)?.trim()
            ?.replace("&amp;", "&")?.replace("&lt;", "<")?.replace("&gt;", ">")?.replace("&quot;", "\"")?.replace("&apos;", "'")

    @Test
    fun thePlistPromptIsExactlyTheStringObjectsCopy() {
        assertTrue(plist.isFile, "run from the composeApp module: ${plist.absolutePath}")
        assertEquals(OrderStrings.cameraUsageDescription, value("NSCameraUsageDescription"))
    }

    @Test
    fun thePromptSaysWhatItIsForAndThatPagesNeverReachPhotos() {
        val text = OrderStrings.cameraUsageDescription
        assertTrue(text.length in 40..300, "short enough for the system dialog: ${text.length}")
        assertTrue("Photos" in text && "encrypted" in text)
    }

    @Test
    fun thePhotosPromptIsExactlyTheStringObjectsCopy() {
        // why: the iOS share sheet offers Save Image for the card PNG and the order page JPEG; with no prompt iOS closes the app on that tap,
        // and there is no iPhone walk before release to catch it (plan 25, D11).
        assertEquals(GuideShareImageStrings.photosAddUsageDescription, value("NSPhotoLibraryAddUsageDescription"))
    }

    @Test
    fun thePlistAsksForNoOtherPrivacyPermission() {
        val keys = Regex("<key>(NS\\w+UsageDescription)</key>").findAll(plist.readText()).map { it.groupValues[1] }.toList()

        assertEquals(
            listOf("NSCameraUsageDescription", "NSPhotoLibraryAddUsageDescription"),
            keys,
            "the camera for the Orders Bank and add-only Photos for Save Image; no Photos reading, microphone, location or contacts",
        )
    }
}
