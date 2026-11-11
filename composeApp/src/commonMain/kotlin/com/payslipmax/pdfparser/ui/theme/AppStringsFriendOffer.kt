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

    /** Heads-up before a free Play period renews; [dateText] is the expiry day exactly as the store holds it. */
    fun renewalNotice(
        dateText: String,
        store: FriendOfferStore,
    ): String = "Your free period ends on $dateText. It renews at ₹${FriendOfferConfig.ANNUAL_PRICE_INR}/yr unless you cancel in ${storeName(store)}."

    private fun storeName(store: FriendOfferStore): String =
        when (store) {
            FriendOfferStore.PLAY -> "Google Play"
            FriendOfferStore.APP_STORE -> "the App Store"
        }

    fun messageTemplate(months: Int): String =
        "I check my payslip & manage my Part II orders with PayslipMax. Fully offline, nothing uploaded. " +
            "Get ${offerLength(months)} Premium free:"

    fun codeLine(code: String): String = "Code: $code"

    /** Google Play's own labels on its purchase sheet; they are Play's, not ours, so check them against the live sheet when Play changes it. */
    const val playPaymentMethodsLabel = "View all payment methods"
    const val playRedeemLabel = "Redeem code"

    /** Where a Play friend types the code: a custom code is accepted only inside the app's purchase sheet, not on Play's Redeem code screen. */
    fun playRedeemSteps(): String =
        "How to redeem:\n" +
            "1. Install the app\n" +
            "2. Tap Settings > \"${AppStrings.settingsPremiumPlanUpgradeTitle}\" > \"${AppStrings.settingsPremiumUpgradeBtn}\"\n" +
            "3. On the Google Play screen, open \"$playPaymentMethodsLabel\"\n" +
            "4. Choose \"$playRedeemLabel\" and enter the code"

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
