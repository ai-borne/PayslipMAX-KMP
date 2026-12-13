package com.payslipmax.pdfparser.guide

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Security evidence for the rule card image path (plan 25, Phase 4), read from the sources because the property is "this code does not
 * exist". From the card to the PNG, the image code builds no intent, opens no sheet and writes no file (that is CardImageShare's alone,
 * pinned in shared's CardImageShareSecurityContractTest); it logs and reports nothing (D10); and it has no way to carry a personal note,
 * a figure, the details text or a name. File lists are explicit so a moved source fails loudly instead of making a scan vacuous.
 */
class GuideImageShareSecurityContractTest {
    private val guideUi = "src/commonMain/kotlin/com/payslipmax/pdfparser/ui/screens/guide"
    private val platformUi = "src/%s/kotlin/com/payslipmax/pdfparser/ui/platform"
    private val domain = "../shared/src/commonMain/kotlin/com/payslipmax/pdfparser/guide/domain"

    private val imagePath =
        listOf(
            "$domain/GuideShareImage.kt",
            "$domain/GuideShareCaption.kt",
            "$guideUi/GuideCardShare.kt",
            "$guideUi/GuideShareImageCard.kt",
            "$guideUi/GuideShareImageSections.kt",
            "$guideUi/GuideShareImageCapture.kt",
            "$guideUi/GuideShareSheet.kt",
            "src/commonMain/kotlin/com/payslipmax/pdfparser/ui/theme/GuideShareImageStrings.kt",
            platformUi.format("commonMain") + "/PngEncoder.kt",
            platformUi.format("androidMain") + "/PngEncoder.android.kt",
            platformUi.format("iosMain") + "/PngEncoder.ios.kt",
        ).associateWith { code(File(it)) }

    /** The file without comments, so a KDoc that names a forbidden thing to say it is absent cannot fail a scan, nor hide code from one. */
    private fun code(file: File): String = file.readText().replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), "").lines().joinToString("\n") { it.substringBefore("//") }

    private fun offenders(pattern: Regex) = imagePath.filterValues { pattern.containsMatchIn(it) }.keys.map { File(it).name }

    @Test
    fun theScansReadTheRealFilesSoTheyAreNotVacuous() {
        assertTrue(imagePath.values.all { it.length > 100 }, imagePath.mapValues { it.value.length }.toString())
    }

    @Test
    fun theImagePathBuildsNoIntentOpensNoSheetAndWritesNoFile() {
        val outward =
            Regex(
                """Intent|ACTION_SEND|createChooser|EXTRA_|FileProvider|UIActivityViewController|presentIosShare|shareText|shareCardImageFile|CardImageShare|""" +
                    """writeBytes|FileOutputStream|NSFileManager|writeToFile|cacheDir|NSTemporaryDirectory|setPrimaryClip|ClipData|UIPasteboard|https?://|openURL|UriHandler""",
            )
        assertEquals(emptyList(), offenders(outward), "drawing and encoding the image must not hand it anywhere; GuidePlatform does that")
    }

    @Test
    fun theImagePathLogsAndReportsNothing() {
        val leaky = Regex("""Logger|println|\bprint\(|Log\.[dievw]\(|Napier|Timber|Firebase|Analytics|CrashReporter|crashReporter|TelemetrySanitizer|setCustomKey|recordException|printStackTrace|NSLog""")
        assertEquals(emptyList(), offenders(leaky), "no share telemetry (D10)")
        val templated = Regex("""(Exception|error|require|check|checkNotNull)\([^)]*\$""")
        assertEquals(emptyList(), offenders(templated), "no exception message built from a value")
    }

    @Test
    fun theImagePathCannotReachANoteAFigureTheDetailsOrTheOfficersProfile() {
        val personal =
            Regex(
                """GuideNote|GuideNotes|notesViewModel|GuideCardNotes|\.figure|\.details|\bprofile\b|Profile\b|\bpins\b|GuidePinsModel|serviceNumber|officerName|PayslipRepository|ParsedPayslip""",
            )
        assertEquals(emptyList(), offenders(personal), "a personal note, figure, profile or payslip reached the image path")
    }

    @Test
    fun theImageModelHasExactlyTheFieldsTheOwnerApprovedSoANewOneNeedsADecision() {
        val model = imagePath.getValue("$domain/GuideShareImage.kt")

        fun fields(of: String) = Regex("""val (\w+):""").findAll(model.substringAfter(of).substringBefore(")")).map { it.groupValues[1] }.toList()
        val public = listOf("facetLabel", "title", "answer", "trust", "rulesAsOf")
        assertEquals(public, fields("data class Lite("), "the lite image (D1) is the public half only")
        assertEquals(public + listOf("cite", "key", "attach", "watch", "cutLevel"), fields("data class Full("))
        assertEquals(listOf("ratesAsOf", "amended", "unverified", "noOfficialSource", "replacedOn", "basis"), fields("data class GuideShareTrust("))
    }
}
