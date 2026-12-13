package com.payslipmax.pdfparser.repository

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Security evidence for sharing a rule card image (plan 25, Phase 4), read from the sources because the property is "this code does not
 * exist": the share code logs and reports nothing, builds no message from a value, reads no file whole, names its one file in one place,
 * creates no other file, takes nothing but the PNG and the caption, and reaches the share sheet only through the two platform calls. The
 * order page and the card image follow one write / present / clear algorithm, so a fix to one cannot miss the other. File lists are
 * explicit so a moved source fails loudly instead of making a scan vacuous.
 */
class CardImageShareSecurityContractTest {
    // Comment lines go, by line, so that a MIME literal or a KDoc sentence cannot hide code from the scans.
    private fun clean(file: File): String =
        file.readLines().map { it.trim() }.filterNot { it.startsWith("/*") || it.startsWith("*") || it.startsWith("//") }.joinToString("\n") { it.substringBefore(" // ") }

    private val repo = "src/commonMain/kotlin/com/payslipmax/pdfparser/repository"
    private val common = "$repo/CardImageShare.kt"
    private val helper = "$repo/PrivateFileShare.kt"
    private val android = "src/androidMain/kotlin/com/payslipmax/pdfparser/repository/AndroidCardImageShare.kt"
    private val ios = "src/iosMain/kotlin/com/payslipmax/pdfparser/repository/IosCardImageShare.kt"
    private val shareCode = listOf(common, helper, android, ios).associateWith { clean(File(it)) }

    @Test
    fun theScansReadTheRealFilesSoTheyAreNotVacuous() {
        assertTrue(shareCode.values.all { it.length > 300 }, shareCode.mapValues { it.value.length }.toString())
    }

    @Test
    fun noShareCodeLogsPrintsReportsOrBuildsAMessageFromAValue() {
        val leaky = Regex("""Logger|println|\bprint\(|Log\.[dievw]\(|Napier|Timber|Firebase|Analytics|CrashReporter|TelemetrySanitizer|setCustomKey|recordException|printStackTrace|NSLog""")
        val templated = Regex("""(Exception|error|require|check|checkNotNull)\([^)]*\$""")
        assertEquals(emptyList(), shareCode.filterValues { leaky.containsMatchIn(it) }.keys.toList(), "no share telemetry (D10)")
        assertEquals(emptyList(), shareCode.filterValues { templated.containsMatchIn(it) }.keys.toList(), "no exception message built from a value")
    }

    @Test
    fun noShareCodeReadsAFileWholeOrWritesAnythingButTheImage() {
        val reads = Regex("""readBytes\(|readAllBytes|readText\(|dataWithContentsOfURL|dataWithContentsOfFile|contentsAtPath|readDataToEndOfFile""")
        assertEquals(emptyList(), shareCode.filterValues { reads.containsMatchIn(it) }.keys.toList())
        assertTrue(!shareCode.getValue(android).contains("createTempFile") && !shareCode.getValue(ios).contains("NSUUID"), "no other file is created")
    }

    @Test
    fun theShareTakesOnlyThePngAndTheCaptionSoNoNoteFigureOrNameHasAWayIn() {
        val contract = shareCode.getValue(common).substringAfter("interface CardImageShare {").substringBefore("\n}")
        val members = contract.lines().map { it.trim() }.filter { it.startsWith("fun ") || it.startsWith("val ") || it.startsWith("var ") }
        assertEquals(listOf("fun share", "fun sweep"), members.map { it.substringBefore("(") })
        val shareParams = shareCode.getValue(common).substringAfter("fun share(").substringBefore("): Result<Unit>").lines().map { it.trim().removeSuffix(",") }.filter { it.isNotEmpty() }
        assertEquals(listOf("png: ByteArray", "caption: String"), shareParams, "a new input to the image share needs a deliberate decision, not a quiet addition")
    }

    @Test
    fun theFileNameLivesInOnePlaceAndTheSheetIsReachedOnlyThroughTheTwoPlatformCalls() {
        assertEquals(1, Regex("""\"PayslipMax-rule\.png\"""").findAll(shareCode.getValue(common)).count())
        assertTrue(listOf(android, ios, helper).none { shareCode.getValue(it).contains("PayslipMax-rule") }, "the name lives in one place")
        val outward = Regex("""https?://|ktor|HttpClient|okhttp|java\.net|URL\(|openURL|UriHandler|WebView|setPrimaryClip|ClipData|ClipboardManager|UIPasteboard|ACTION_SEND|startActivity|Intent""")
        assertEquals(emptyList(), shareCode.filterValues { outward.containsMatchIn(it) }.keys.toList(), "the platform calls are shareCardImageFile and presentIosShare, in their own files")
        assertTrue(shareCode.getValue(android).contains("::shareCardImageFile") && shareCode.getValue(ios).contains("presentIosShare"))
        // The real sheet calls cannot run off-device, so what they are handed is pinned here: the PNG file and the caption beside it.
        assertTrue(shareCode.getValue(ios).contains("presentIosShare(listOf(NSURL.fileURLWithPath(path), caption), onDone)"), "iOS offers the file and the caption")
        val utils = clean(File("src/androidMain/kotlin/com/payslipmax/pdfparser/utils/ShareUtils.kt"))
        assertTrue(utils.contains("""shareCacheFile(file, "image/png", caption)"""), "Android offers a PNG with its caption")
    }

    @Test
    fun thePageAndTheImageFollowOneAlgorithmAndOnlyThePageAndBackupSharesSendNoCaption() {
        val page = clean(File("$repo/PageShare.kt"))
        val image = shareCode.getValue(common)
        assertTrue(listOf(page, image).all { it.contains("shareThroughPrivateFile(") }, "both shares use the one helper")
        assertTrue(listOf(page, image).none { Regex("""\btry\b|\bcatch\b""").containsMatchIn(it) }, "neither share keeps a copy of the clean-up rules")
        assertEquals(2, Regex("""shareThroughPrivateFile\(""").findAll(page + image).count())

        val utils = clean(File("src/androidMain/kotlin/com/payslipmax/pdfparser/utils/ShareUtils.kt"))
        assertTrue(utils.contains("""fun shareBackupFile(file: File) = shareCacheFile(file, "application/octet-stream")"""), "the backup share sends no caption")
        assertTrue(utils.contains("""fun shareImageFile(file: File) = shareCacheFile(file, "image/jpeg")"""), "the page share sends no caption")
        assertEquals(1, Regex("""EXTRA_TEXT""").findAll(utils.substringAfter("fun cacheFileChooser(")).count(), "the caption is the one optional extra")
    }

    @Test
    fun theImageIsBoundOnceAndSweptAtLaunchOnBothPlatforms() {
        assertTrue(clean(File("$repo/../di/Koin.kt")).contains("single<CardImageShare> { provideCardImageShare() }"))
        assertTrue(clean(File("../composeApp/src/androidMain/kotlin/com/payslipmax/pdfparser/PayslipApplication.kt")).contains("CardImageShare>().sweep()"))
        assertTrue(clean(File("../composeApp/src/iosMain/kotlin/com/payslipmax/pdfparser/MainViewController.kt")).contains("CardImageShare>().sweep()"))
    }
}
