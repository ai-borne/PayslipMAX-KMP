package com.payslipmax.pdfparser.ui.theme

import com.payslipmax.pdfparser.ui.platform.FriendOfferStore
import com.payslipmax.pdfparser.ui.screens.friendoffer.FriendOfferConfig

/** Friend Offer copy (docs/Plan/16_FriendOffer_PhasePlan.md). The offer length always comes from [FriendOfferConfig]; never type "3 months" here.
 * Every constant must be used: `UiResourceUsageSourceTest` rejects unused ones. */
object AppStringsFriendOffer {
    fun offerLength(months: Int): String = if (months == 1) "1 month" else "$months months"

    const val rowIcon = "🎁"
    const val rowTitle = "Invite a friend"
    const val sheetTitle = "Share PayslipMax with a friend"
    const val shareChooserTitle = "PayslipMax"
    const val shareLabel = "Share"
    const val copyLabel = "Copy"
    const val copiedLabel = "Copied"
    const val privacyLine = "Only the message above is shared. None of your payslip data, name or account details leave your phone."

    fun rowSubtitle(months: Int): String = "Give a friend ${offerLength(months)} of Premium free"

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
