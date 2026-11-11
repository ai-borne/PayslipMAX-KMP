package com.payslipmax.pdfparser.ui.screens.friendoffer

import com.payslipmax.pdfparser.ui.platform.FriendOfferStore
import com.payslipmax.pdfparser.ui.theme.AppStrings
import com.payslipmax.pdfparser.ui.theme.AppStringsFriendOffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Why: the share text is the only thing the feature sends out; it must carry exactly the offer and nothing else. */
class FriendOfferMessageTest {
    private val config = FriendOfferConfig.DEFAULT
    private val template = AppStringsFriendOffer.messageTemplate(config.months)

    private fun count(
        text: String,
        part: String,
    ): Int = text.windowed(part.length).count { it == part }

    private fun message(store: FriendOfferStore): String = assertNotNull(FriendOfferMessage.forStore(store, config))

    @Test
    fun privacyBuilderOutputIsExactlyTheThreeParts() {
        assertEquals("T\n\nL\n\nC", FriendOfferMessage.build(template = "T", link = "L", code = "C"))
    }

    @Test
    fun optionalNoteIsAppendedLast() {
        assertEquals("T\n\nL\n\nC\n\nN", FriendOfferMessage.build("T", "L", "C", note = "N"))
    }

    @Test
    fun stepsComeBetweenTheCodeAndTheNote() {
        assertEquals("T\n\nL\n\nC\n\nS\n\nN", FriendOfferMessage.build("T", "L", "C", note = "N", steps = "S"))
    }

    @Test
    fun playMessageHasTemplateLinkAndCodeExactlyOnceInOrder() {
        val text = message(FriendOfferStore.PLAY)
        val link = config.listingUrl(FriendOfferStore.PLAY)
        listOf(template, link, config.code).forEach { assertEquals(1, count(text, it), it) }
        assertTrue(text.indexOf(template) < text.indexOf(link) && text.indexOf(link) < text.indexOf(config.code))
    }

    @Test
    fun appleMessageCarriesTheCodeOnlyInsideTheRedeemLink() {
        val text = message(FriendOfferStore.APP_STORE)
        val link = config.appStoreRedeemUrl
        assertEquals(1, count(text, template))
        assertEquals(1, count(text, link))
        assertEquals(1, count(text, FriendOfferConfig.APP_STORE_OFFER_CODE), "the redeem link already carries the code; a Code: line would repeat it")
        assertEquals(0, count(text, config.code), "Apple's text must not carry the Play code")
        assertTrue(text.indexOf(template) < text.indexOf(link))
    }

    /**
     * Why: a Play custom code is applied only from the purchase sheet inside the app (Play's own Redeem code screen rejects it, observed on a
     * clean account 2026-11-11), so a friend who gets only "Code: X" has nowhere obvious to type it. The steps name the real in-app labels.
     */
    @Test
    fun playMessageSaysWhereToTypeTheCodeUsingTheRealInAppLabels() {
        val text = message(FriendOfferStore.PLAY)
        val steps = AppStringsFriendOffer.playRedeemSteps()
        assertEquals(1, count(text, steps))
        assertTrue(text.indexOf(AppStringsFriendOffer.codeLine(config.code)) < text.indexOf(steps))
        assertTrue(AppStrings.settingsPremiumPlanUpgradeTitle in steps && AppStrings.settingsPremiumUpgradeBtn in steps)
        assertTrue("payment methods" in steps)
    }

    /** Why: readers skip a dense block; the steps must be a numbered list and every part must sit apart by a blank line. */
    @Test
    fun playMessageIsSpacedAndTheStepsAreANumberedList() {
        val text = message(FriendOfferStore.PLAY)
        val lines = AppStringsFriendOffer.playRedeemSteps().lines()
        assertTrue(lines.size >= 4 && lines.drop(1).withIndex().all { (i, l) -> l.startsWith("${i + 1}. ") }, "steps are not 1., 2., 3. lines")
        assertTrue("\n\n${config.listingUrl(FriendOfferStore.PLAY)}\n\n" in text, "the link needs a blank line either side")
        assertTrue("\n\n${AppStringsFriendOffer.codeLine(config.code)}\n\n" in text, "the code line needs a blank line either side")
    }

    @Test
    fun appleMessageHasNoRedeemSteps() {
        assertEquals(0, count(message(FriendOfferStore.APP_STORE), AppStringsFriendOffer.playRedeemSteps()))
    }

    @Test
    fun bothMessagesMentionPartTwoOrders() {
        FriendOfferStore.entries.forEach { assertTrue("Part II" in message(it)) }
    }

    @Test
    fun storesDifferOnlyByLinkCodeAndRenewalDisclosure() {
        val play = message(FriendOfferStore.PLAY)
        val apple = message(FriendOfferStore.APP_STORE)
        val playRest =
            play
                .replace(config.listingUrl(FriendOfferStore.PLAY), "")
                .replace(AppStringsFriendOffer.codeLine(config.code), "")
                .replace(AppStringsFriendOffer.playRedeemSteps(), "")
                .replace(AppStringsFriendOffer.renewalLine(FriendOfferStore.PLAY, config), "")
        val appleRest = apple.replace(config.appStoreRedeemUrl, "")
        assertEquals(appleRest.filterNot { it.isWhitespace() }, playRest.filterNot { it.isWhitespace() })
    }

    @Test
    fun playDisclosesRenewalAndAppleDoesNot() {
        val renews = AppStringsFriendOffer.renewalLine(FriendOfferStore.PLAY, config)
        assertTrue(renews in message(FriendOfferStore.PLAY))
        assertTrue("renews" !in message(FriendOfferStore.APP_STORE))
        assertTrue("${FriendOfferConfig.ANNUAL_PRICE_INR}" in renews)
    }

    @Test
    fun blankInputReturnsNullInsteadOfRendering() {
        assertNull(FriendOfferMessage.build(template = " ", link = "L", code = "C"))
        assertNull(FriendOfferMessage.build(template = "T", link = "", code = "C"))
        assertNull(FriendOfferMessage.build(template = "T", link = "L", code = "\n"))
        assertNull(FriendOfferMessage.build("T", "L", "C", note = " "))
    }

    @Test
    fun forStoreReturnsNullWhenConfigIsInvalid() {
        FriendOfferStore.entries.forEach {
            assertNull(FriendOfferMessage.forStore(it, config.copy(code = "")))
        }
    }
}
