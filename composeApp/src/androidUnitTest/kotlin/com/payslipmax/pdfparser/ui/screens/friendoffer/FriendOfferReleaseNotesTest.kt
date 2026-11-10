package com.payslipmax.pdfparser.ui.screens.friendoffer

import com.payslipmax.pdfparser.ui.theme.AppStringsFriendOffer
import java.io.File
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The store release notes must promise what the app's share message promises, per platform (docs/Plan/16_FriendOffer_PhasePlan.md, P5):
 * the same offer length from [FriendOfferConfig], "renews" only on Android (the Play trial renews, the Apple offer does not), and the
 * Play note inside Play's 500-character limit. A note that drifts from the console terms is a surprise-charge risk for the user.
 */
class FriendOfferReleaseNotesTest {
    private val version = File("../version.properties").readLines().first { it.startsWith("MARKETING_VERSION=") }.substringAfter("=").trim()
    private val android = File("fastlane/release_notes/$version/whats_new_en-IN.txt")
    private val ios = File("../iosApp/fastlane/release_notes/$version/whats_new.txt")
    private val iosDir = File("../iosApp/fastlane/release_notes/$version")
    private val length = AppStringsFriendOffer.offerLength(FriendOfferConfig.DEFAULT.months)

    @Test
    fun releaseNotesExistWhenTheOfferShips() {
        if (!isFriendOfferEnabled()) return
        assertTrue(android.exists() && ios.exists(), "Friend Offer is on; $version needs release notes for both stores")
    }

    @Test
    fun androidNoteStatesTheOfferLengthAndTheRenewalAndFitsPlay() {
        if (!android.exists()) return
        val text = android.readText()
        assertTrue(length in text, "Android note must state $length")
        assertTrue("renews" in text, "the Play trial renews; the note must say so")
        assertTrue(text.length <= 500, "Play release notes are limited to 500 characters")
    }

    @Test
    fun iosNoteStatesTheOfferLengthAndNeverClaimsARenewal() {
        if (!ios.exists()) return
        val text = ios.readText()
        assertTrue(length in text, "iOS note must state $length")
        assertFalse("renew" in text.lowercase().replace("auto-renew", ""), "the Apple offer does not renew; the note must not say it does")
    }

    // The App Store description (Fastfile lane apply_version_listing_text reads description.txt + promotional_text.txt) must carry the
    // Friend Offer and Part II, keep Apple's 4000/170 character limits and the EULA link (Guideline 3.1.2), and never promise a renewal of the offer.
    @Test
    fun appStoreDescriptionCarriesTheOfferAndKeepsAppleRequirements() {
        if (!isFriendOfferEnabled()) return
        val description = File(iosDir, "description.txt").also { assertTrue(it.exists(), "$version needs an App Store description") }.readText().trim()
        assertTrue(description.length <= 4000, "App Store description limit is 4000 (was ${description.length})")
        assertTrue("Part II" in description, "the description must mention Part II orders")
        assertTrue(length in description, "the description must state $length")
        assertTrue("https://www.apple.com/legal/internet-services/itunes/dev/stdeula/" in description, "EULA link is required (Guideline 3.1.2)")
        val withoutBilling = description.replace("auto-renewing subscription", "")
        assertFalse("renew" in withoutBilling.lowercase(), "the Apple offer does not renew; only the Premium billing sentence may say so")
        val promo = File(iosDir, "promotional_text.txt").also { assertTrue(it.exists()) }.readText().trim()
        assertTrue(promo.length <= 170, "promotional text limit is 170 (was ${promo.length})")
    }
}
