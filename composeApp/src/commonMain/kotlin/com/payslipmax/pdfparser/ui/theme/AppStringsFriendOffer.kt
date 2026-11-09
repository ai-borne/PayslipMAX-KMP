package com.payslipmax.pdfparser.ui.theme

import com.payslipmax.pdfparser.ui.platform.FriendOfferStore
import com.payslipmax.pdfparser.ui.screens.friendoffer.FriendOfferConfig

/** Friend Offer copy (docs/Plan/16_FriendOffer_PhasePlan.md). The offer length always comes from [FriendOfferConfig]; never type "3 months" here.
 * Row, sheet, privacy and code-label strings arrive with the composables in P3: `UiResourceUsageSourceTest` rejects unused constants. */
object AppStringsFriendOffer {
    fun offerLength(months: Int): String = if (months == 1) "1 month" else "$months months"

    fun messageTemplate(months: Int): String =
        "I check my payslip & manage my Part II orders with PayslipMax. Fully offline, nothing uploaded. " +
            "Get ${offerLength(months)} Premium free:"

    fun codeLine(code: String): String = "Code: $code"

    /** Per-store renewal terms: the Play trial auto-renews, the Apple offer does not (and must not be described as renewing). */
    fun renewalLine(
        store: FriendOfferStore,
        config: FriendOfferConfig,
    ): String =
        when (store) {
            FriendOfferStore.PLAY ->
                "Free for ${offerLength(config.months)}, then renews at ₹${FriendOfferConfig.ANNUAL_PRICE_INR}/yr unless you cancel."
            FriendOfferStore.APP_STORE -> "Free for ${offerLength(config.months)}. It ends on its own; nothing is charged."
        }
}
