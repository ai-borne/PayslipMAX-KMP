package com.payslipmax.pdfparser.ui.screens.friendoffer

import com.payslipmax.pdfparser.ui.platform.FriendOfferStore
import com.payslipmax.pdfparser.ui.theme.AppStringsFriendOffer

/**
 * Pure builder of the share text. It receives only copy, a link and a code, so no payslip, profile or billing data can reach the message;
 * `FriendOfferMessageTest` pins the output to the plain concatenation of its inputs. No regex, no formatting library.
 */
object FriendOfferMessage {
    /** A blank line between parts: a dense block gets skipped, spaced parts get read. */
    private const val SEPARATOR = "\n\n"

    /** Joins the parts in order; a null [code], [steps] or [note] is omitted on purpose, a blank part anywhere else returns null. */
    fun build(
        template: String,
        link: String,
        code: String?,
        note: String? = null,
        steps: String? = null,
    ): String? {
        val parts = listOfNotNull(template, link, code, steps, note)
        return if (parts.any { it.isBlank() }) null else parts.joinToString(SEPARATOR)
    }

    /**
     * The message for [store]. Apple's redeem link already carries the code, so no "Code:" line repeats it; Google Play has no link
     * for custom codes, so it gets the listing link, the code line, the steps to type it in the app and the renewal disclosure (its free period renews).
     */
    fun forStore(
        store: FriendOfferStore,
        config: FriendOfferConfig = FriendOfferConfig.DEFAULT,
    ): String? {
        if (!config.isValid(store)) return null
        val template = AppStringsFriendOffer.messageTemplate(config.months)
        val redeemUrl = config.redeemUrl(store)
        return if (redeemUrl != null) {
            build(template, redeemUrl, code = null)
        } else {
            build(
                template = template,
                link = config.listingUrl(store),
                code = AppStringsFriendOffer.codeLine(config.code),
                steps = AppStringsFriendOffer.playRedeemSteps(),
                note = if (config.renews(store)) AppStringsFriendOffer.renewalLine(store, config) else null,
            )
        }
    }
}
