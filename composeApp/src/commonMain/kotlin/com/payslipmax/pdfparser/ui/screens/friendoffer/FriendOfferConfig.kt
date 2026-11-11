package com.payslipmax.pdfparser.ui.screens.friendoffer

import com.payslipmax.pdfparser.ui.platform.FriendOfferStore

/**
 * Single source of truth for the Friend Offer: per-store listing link, redeem link (Apple only), the store offer code and the offer length.
 * Changing an offer in a store console means changing the value here in the same release (docs/Plan/16_FriendOffer_PhasePlan.md).
 * Pure data and character checks only: no regex, so no Kotlin/Native regex risk.
 */
data class FriendOfferConfig(
    /** The code a friend types (Google Play custom code). Apple's code lives in [appStoreRedeemUrl], which carries it. */
    val code: String,
    val months: Int,
    val playListingUrl: String,
    val appStoreListingUrl: String,
    /** Apple's redeem link applies the code. Google Play custom codes have no link: they are typed at the Play purchase screen. */
    val appStoreRedeemUrl: String,
) {
    fun listingUrl(store: FriendOfferStore): String =
        when (store) {
            FriendOfferStore.PLAY -> playListingUrl
            FriendOfferStore.APP_STORE -> appStoreListingUrl
        }

    fun redeemUrl(store: FriendOfferStore): String? =
        when (store) {
            FriendOfferStore.PLAY -> null
            FriendOfferStore.APP_STORE -> appStoreRedeemUrl
        }

    /** Whether the free period renews into a paid year: Play's custom-code trial does, Apple's offer was created without auto-renew. */
    fun renews(store: FriendOfferStore): Boolean = store == FriendOfferStore.PLAY

    /** True when everything the share message would carry for [store] is safe to send. */
    fun isValid(store: FriendOfferStore): Boolean =
        months > 0 &&
            isValidCode(code) &&
            isValidLink(listingUrl(store), hostFor(store)) &&
            redeemUrl(store).let { it == null || isValidLink(it, hostFor(store)) }

    companion object {
        const val ANNUAL_PRICE_INR: Int = 999
        private const val PLAY_HOST = "play.google.com"
        private const val APP_STORE_HOST = "apps.apple.com"
        private const val ANDROID_PACKAGE = "in.aiborne.payslipmax"
        private const val APPLE_APP_ID = "6809181013"

        /** Play locks a custom code for good and PAYSLIPMAX3 was burned, so the live Play promotion uses its own code. */
        const val PLAY_OFFER_CODE = "FRIENDMAX3"
        const val APP_STORE_OFFER_CODE = "PAYSLIPMAX3"

        /** Offer "Friend Offer 3 Months" created 2026-11-09 on Apple, a Play promotion with PLAY_OFFER_CODE; codes expire 2027-05-08. */
        val DEFAULT =
            FriendOfferConfig(
                code = PLAY_OFFER_CODE,
                months = 3,
                playListingUrl = "https://$PLAY_HOST/store/apps/details?id=$ANDROID_PACKAGE",
                appStoreListingUrl = "https://$APP_STORE_HOST/app/id$APPLE_APP_ID",
                appStoreRedeemUrl = "https://$APP_STORE_HOST/redeem?ctx=offercodes&id=$APPLE_APP_ID&code=$APP_STORE_OFFER_CODE",
            )

        private fun hostFor(store: FriendOfferStore): String =
            when (store) {
                FriendOfferStore.PLAY -> PLAY_HOST
                FriendOfferStore.APP_STORE -> APP_STORE_HOST
            }

        private fun isValidCode(value: String): Boolean = value.isNotEmpty() && value.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' }

        private fun isValidLink(
            url: String,
            host: String,
        ): Boolean {
            if (!url.startsWith("https://")) return false
            if (url.any { it <= ' ' || it == '\u007f' }) return false
            val authority = url.removePrefix("https://").takeWhile { it != '/' && it != '?' && it != '#' }
            return authority == host
        }
    }
}
