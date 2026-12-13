package com.payslipmax.pdfparser.ui.screens.guide

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.payslipmax.pdfparser.guide.GuideBundleContract
import com.payslipmax.pdfparser.guide.GuideShareImageContract
import com.payslipmax.pdfparser.guide.domain.GuideShareImage
import com.payslipmax.pdfparser.guide.domain.GuideShareTrust
import com.payslipmax.pdfparser.guide.model.GuideBasis
import com.payslipmax.pdfparser.ui.theme.GuideShareImageStrings
import com.payslipmax.pdfparser.ui.theme.PDFParserTheme
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Plan 25 Phase 3: the PNG that leaves the phone. Robolectric lays the card out but never runs a draw pass of its own, so [png]
 * draws the window once into a throwaway software canvas (what the screen does every frame on a phone); the bytes then come from
 * the production path, the card's own GraphicsLayer, its snapshot and [com.payslipmax.pdfparser.ui.platform.encodePng].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GuideShareImageCaptureUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val noTrust = GuideShareTrust(null, amended = false, unverified = false, noOfficialSource = false, replacedOn = null, basis = null)
    private val everyTrust = GuideShareTrust("2026-01", amended = true, unverified = false, noOfficialSource = true, replacedOn = "2026-11-15", basis = GuideBasis.OPEN_SOURCE)

    private fun full(
        key: List<String> = listOf("Key alpha", "Key bravo", "Key charlie", "Key delta"),
        attach: List<String> = listOf("Attach alpha"),
        watch: List<String> = listOf("Watch alpha"),
        answer: String = "A fixed daily amount.",
        trust: GuideShareTrust = noTrust,
    ) = GuideShareImage.Full("How much", "Food on TD: how much?", answer, trust, "2026-11-10", "Rule 114 TR", key, attach, watch)

    private fun lines(
        name: String,
        count: Int,
    ) = (1..count).map { "$name line $it" }

    private var image by mutableStateOf<GuideShareImage>(full())
    private var hostile by mutableStateOf(false)
    private lateinit var capture: ShareImageCapture
    private lateinit var root: View

    @Before
    fun host() {
        composeRule.setContent {
            root = LocalView.current.rootView
            capture = rememberShareImageCapture()
            // The hostile host is a dark-theme, large-text phone with a magenta text colour and style in scope (P2).
            val density = if (hostile) Density(2.75f, fontScale = 1.6f) else LocalDensity.current
            PDFParserTheme(darkTheme = hostile) {
                CompositionLocalProvider(LocalDensity provides density, LocalContentColor provides if (hostile) Color.Magenta else Color.Unspecified) {
                    ProvideTextStyle(if (hostile) TextStyle(color = Color.Magenta, fontSize = 9.sp) else TextStyle.Default) {
                        Box(Modifier.fillMaxSize()) { GuideShareImageCapture(image, capture) }
                    }
                }
            }
        }
    }

    private fun fitOf(next: GuideShareImage): ShareImageFit {
        image = next
        composeRule.waitForIdle()
        return checkNotNull(capture.fit)
    }

    private fun png(next: GuideShareImage): ByteArray {
        fitOf(next)
        composeRule.runOnUiThread { root.draw(Canvas(Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888))) }
        return runBlocking { capture.png() }
    }

    private fun showing(text: String): Boolean = composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun theSentImageIsAPngExactly1080WideAtTheCardsOwnHeight() {
        // why: D6. WhatsApp shows a 1080 px wide image sharp on every phone; the height follows the content, so a short card is short.
        listOf(full(), GuideShareImage.Lite("How much", "Food on TD: how much?", "A fixed daily amount.", everyTrust, "2026-11-10")).forEach { shared ->
            val (width, height) = GuideShareImageContract.pngSize(png(shared))
            val fit = checkNotNull(capture.fit)

            assertEquals(1080, width)
            assertEquals(fit.size.height, height, "the PNG is not the card the fit loop laid out")
            assertTrue(height < 1920, "a short card should not be stretched to the cap: $height")
            assertEquals(shared, fit.image, "a card that fits must not lose a section")
        }
    }

    @Test
    fun nothingIsSentBeforeTheCardHasBeenDrawn() {
        // why: a tap before the first frame must fail loud, never hand WhatsApp an empty or transparent image.
        fitOf(full())

        assertFailsWith<IllegalStateException> { runBlocking { capture.png() } }
    }

    @Test
    fun anOverLongCardIsCutOnlyAsFarAsItMustBe() {
        // why: D5. Each cut drops the next section in the owner's order, and only while the image is over 1920 px, so a card loses
        // no more than it must: a long Watch out costs Watch out alone, not Attach or the fourth key point.
        val longWatch = full(watch = lines("Watch", 40))
        val longAttachToo = full(attach = lines("Attach", 40), watch = lines("Watch", 40))
        val longKey = full(key = lines("Key", 40))

        listOf(longWatch to 1, longAttachToo to 2, longKey to GuideShareImage.Full.MAX_CUT_LEVEL).forEach { (tall, level) ->
            val (width, height) = GuideShareImageContract.pngSize(png(tall))
            assertEquals(tall.cut(level), capture.fit?.image)
            assertEquals(1080, width)
            assertTrue(height <= 1920, "cut level $level still gives $height px")
            if (tall == longWatch) assertTrue(showing("Attach alpha") && showing("Key delta"), "the long Watch out card lost more than Watch out")
        }
    }

    @Test
    fun aCardTooTallEvenAtTheDeepestCutKeepsItsWarningsAndBrandOverTheCap() {
        // why: P1 outranks D6. The answer, the cite and the warnings are never cut, so an image they alone push past 1920 px keeps
        // its own height rather than lose a warning or the brand band. No shipped card gets here (pinned below).
        val tall = full(answer = lines("Answer", 60).joinToString(" "), trust = everyTrust)

        val (_, height) = GuideShareImageContract.pngSize(png(tall))

        assertEquals(tall.cut(GuideShareImage.Full.MAX_CUT_LEVEL), capture.fit?.image)
        assertTrue(height > 1920, "the synthetic card was meant to stay over the cap: $height")
        everyTrust.imageWarnings().plus(everyTrust.imageChips().map { it.text }).forEach { assertTrue(showing(it), "'$it' was lost") }
        assertTrue(showing(GuideShareImageStrings.brandName) && showing("Rule 114 TR"))
    }

    @Test
    fun everyShippedCardFitsIn1920PxAndTheTallestIsSentAsOnePng() {
        // why: D6 on the real data, measured with this platform's font (iOS has its own test): no officer can send an image over the
        // cap, and the tallest real card goes all the way to a 1080 px PNG.
        val bundle = GuideBundleContract.parseShippedBundle(runBlocking { GuideBundleContract.readShippedBundleText() })
        val images = GuideShareImageContract.everyShareImage(bundle)
        assertEquals(2 * bundle.cards.size - 2, images.size, "every card but the TD summary shares a full and a lite image")

        val tallest = GuideShareImageContract.assertEveryImageFits(images.map { (id, shared) -> id to fitOf(shared) })
        val (width, height) = GuideShareImageContract.pngSize(png(tallest))

        assertEquals(1080, width)
        assertTrue(height <= 1920, "${tallest.title} gives $height px")
    }

    @Test
    fun aDarkThemeLargeTextPhoneSendsTheSameBytes() {
        // why: P2. Every forward of a card must look the same whatever the sender's theme or text size; Phase 2 proved it on the text
        // layout, this proves it on the bytes that leave, fills and the logo included.
        val shared = full(trust = everyTrust)
        val plain = png(shared)

        hostile = true
        val themed = png(shared)

        assertIs<GuideShareImage.Full>(capture.fit?.image)
        assertContentEquals(plain, themed, "the PNG changed with the phone's theme or text size")
    }
}
