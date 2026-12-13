package com.payslipmax.pdfparser.ui.screens.guide

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.payslipmax.pdfparser.guide.domain.GuideShareImage
import com.payslipmax.pdfparser.guide.domain.GuideShareTrust
import com.payslipmax.pdfparser.guide.model.GuideBasis
import com.payslipmax.pdfparser.ui.theme.GuideShareImageStrings
import com.payslipmax.pdfparser.ui.theme.GuideStrings
import com.payslipmax.pdfparser.ui.theme.PDFParserTheme
import com.payslipmax.pdfparser.ui.theme.ShareCardColors
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Plan 25 Phase 2: what the shared card image draws. Every text is unique, so "absent" means left out, not merely unlabelled. The
 * window is 1080 x 2400 px at density 1 so the whole image is laid out on screen. Real text shaping (NATIVE graphics). Pixels are
 * not compared here: Robolectric's window capture never gets its forced redraw; Phase 3 tests the PNG from its own GraphicsLayer.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1080dp-h2400dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GuideShareImageCardUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val noTrust = GuideShareTrust(null, amended = false, unverified = false, noOfficialSource = false, replacedOn = null, basis = null)
    private val keys = listOf("Key alpha", "Key bravo", "Key charlie", "Key delta")

    private fun full(trust: GuideShareTrust = noTrust) =
        GuideShareImage.Full("How much", "Food on TD: how much?", "A fixed daily amount.", trust, "2026-11-10", "Rule 114 TR", keys, listOf("Attach alpha"), listOf("Watch alpha"))

    private fun lite(trust: GuideShareTrust = noTrust) = GuideShareImage.Lite("How much", "Food on TD: how much?", "A fixed daily amount.", trust, "2026-11-10")

    private var image by mutableStateOf<GuideShareImage>(full())

    private fun show(first: GuideShareImage) {
        image = first
        composeRule.setContent { GuideShareImageCard(image) }
    }

    private fun showing(text: String): Boolean = composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun assertShown(vararg texts: String) = texts.forEach { assertTrue(showing(it), "'$it' should be on the image") }

    private fun assertNotShown(vararg texts: String) = texts.forEach { assertTrue(!showing(it), "'$it' should not be on the image") }

    private val sectionLabels = listOf(GuideStrings.sectionAuthority, GuideStrings.sectionKeyPoints, GuideStrings.sectionAttach, GuideStrings.sectionWatchOut).map { it.uppercase() }

    @Test
    fun aFullImageShowsEverySectionItIsGiven() {
        show(full())

        assertShown("HOW MUCH", "Food on TD: how much?", "A fixed daily amount.", "Rule 114 TR", *keys.toTypedArray(), "Attach alpha", "Watch alpha")
        assertShown(*sectionLabels.toTypedArray())
        assertShown(GuideShareImageStrings.footer("2026-11-10"), GuideShareImageStrings.brandName, GuideShareImageStrings.brandTagline)
        // why: the "full checklist in the app" line on a complete image would tell the reader something is missing when nothing is.
        assertNotShown(GuideShareImageStrings.fullChecklist)
    }

    @Test
    fun aCutImageDropsSectionsInTheOwnersOrderAndSaysSo() {
        // why: owner decision D5. Watch out goes first, then Attach, then key points after the third; the cite always stays.
        show(full().cut(1))
        assertNotShown("Watch alpha", GuideStrings.sectionWatchOut.uppercase())
        assertShown("Attach alpha", "Key delta", "Rule 114 TR", GuideShareImageStrings.fullChecklist)

        image = full().cut(GuideShareImage.Full.MAX_CUT_LEVEL)
        composeRule.waitForIdle()
        assertNotShown("Watch alpha", "Attach alpha", GuideStrings.sectionAttach.uppercase(), "Key delta")
        assertShown("Key alpha", "Key bravo", "Key charlie", "Rule 114 TR", GuideShareImageStrings.fullChecklist)
    }

    @Test
    fun aLiteImageShowsTitleAnswerAndBrandButNoAuthorityOrSection() {
        // why: owner decision D1. A free user's forward carries no Premium heading, not even an empty one or a "locked" teaser.
        show(lite())

        assertShown("Food on TD: how much?", "A fixed daily amount.", GuideShareImageStrings.footer("2026-11-10"), GuideShareImageStrings.brandName)
        assertNotShown(*sectionLabels.toTypedArray())
        assertNotShown(GuideShareImageStrings.fullChecklist, GuideStrings.lockedTitle)
    }

    @Test
    fun everyTrustKindIsDrawnOnEveryImageAtEveryCut() {
        // why: decision P1. A forwarded image has no app around it, so no warning may be lost to the lite card or to a cut.
        val kinds =
            listOf(
                noTrust.copy(replacedOn = "2026-11-15"),
                noTrust.copy(ratesAsOf = "2026-01"),
                noTrust.copy(amended = true),
                noTrust.copy(unverified = true),
                noTrust.copy(basis = GuideBasis.OPEN_SOURCE),
                noTrust.copy(basis = GuideBasis.DOPT_OM),
                noTrust.copy(noOfficialSource = true),
            )
        show(lite())
        kinds.forEach { trust ->
            listOf(lite(trust), full(trust), full(trust).cut(GuideShareImage.Full.MAX_CUT_LEVEL)).forEach { next ->
                image = next
                composeRule.waitForIdle()
                trust.imageChips().forEach { assertShown(it.text) }
                trust.imageWarnings().forEach { assertShown(it) }
                if (trust.imageWarnings().isNotEmpty()) assertShown(GuideShareImageStrings.checkBeforeYouRely.uppercase())
            }
        }
    }

    @Test
    fun aDarkThemeLargeTextPhoneGivesTheSameLightImage() {
        // why: decision P2. Every shared image must look the same and stay 1080 px wide, whatever the sender's theme or text size;
        // a Material Text inside the card would pick up the hostile colour, style or density below and fail this.
        var hostile by mutableStateOf(false)
        composeRule.setContent {
            val outer = if (hostile) Density(2.75f, fontScale = 1.6f) else LocalDensity.current
            PDFParserTheme(darkTheme = hostile) {
                CompositionLocalProvider(LocalDensity provides outer, LocalContentColor provides Color.Magenta) {
                    ProvideTextStyle(TextStyle(color = Color.Magenta, fontSize = 9.sp)) { GuideShareImageCard(full(), Modifier.testTag(TAG)) }
                }
            }
        }
        val plain = drawn()
        hostile = true
        composeRule.waitForIdle()
        val themed = drawn()

        assertEquals(1080, composeRule.onNodeWithTag(TAG).fetchSemanticsNode().size.width)
        assertEquals(plain, themed, "the image's text changed with the phone's theme or text size")
        themed.forEach { text ->
            assertTrue(text.color in paletteColors, "'${text.text}' is drawn in ${text.color}, not a share card colour")
            assertEquals(1f to 1f, text.density to text.fontScale, "'${text.text}' is not drawn at density 1, font scale 1")
        }
    }

    @Test
    fun theCardsSourcesReadNoThemeValue() {
        // why: P2 again, for what the text check above cannot see (box fills, borders, the band). Read as text, as
        // GuideSecurityContractTest does, because the property is "this code does not exist".
        val files = listOf("GuideShareImageCard.kt", "GuideShareImageSections.kt").map { File("src/commonMain/kotlin/com/payslipmax/pdfparser/ui/screens/guide/$it") }
        files.forEach { assertTrue(it.isFile, "${it.path} was not found, so the scan would prove nothing") }
        val banned = listOf("MaterialTheme", "LocalContentColor", "LocalTextStyle", "isSystemInDarkTheme", "androidx.compose.material3")
        val hits = files.flatMap { f -> f.readLines().mapIndexedNotNull { i, line -> if (banned.any(line::contains)) "${f.name}:${i + 1}" else null } }

        assertEquals(emptyList(), hits, "the share card reads a theme value; it must use ShareCardColors / ShareCardText only")
    }

    /** How each text on the card is laid out: its resolved colour, size and density, read back from the text layout itself. */
    private data class DrawnText(val text: String, val color: Color, val fontSize: Float, val density: Float, val fontScale: Float)

    private fun drawn(): List<DrawnText> =
        composeRule.onAllNodes(hasAnyAncestor(hasTestTag(TAG)) and SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult)).fetchSemanticsNodes().map { node ->
            val layouts = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
            val input = layouts.single().layoutInput
            DrawnText(input.text.text, input.style.color, input.style.fontSize.value, input.density.density, input.density.fontScale)
        }.also { assertTrue(it.size > 10, "the card's texts were not found") }

    private val paletteColors =
        with(ShareCardColors) {
            setOf(Title, Answer, ListText, Muted, Facet, WatchOut, AuthorityLabel, AuthorityText, WarningLabel, WarningText, ChipWarningText, ChipChangeText, ChipInfoText, BrandName, BrandTagline)
        }

    private companion object {
        const val TAG = "share-card"
    }
}
