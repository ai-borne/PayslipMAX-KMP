package com.payslipmax.pdfparser.ui.screens.friendoffer

import com.payslipmax.pdfparser.subscription.LaunchFlags
import com.payslipmax.pdfparser.ui.platform.FriendOfferStore
import com.payslipmax.pdfparser.ui.platform.friendOfferStore

/**
 * Whether the Friend Offer surfaces exist: the dark-launch flag [LaunchFlags.FRIEND_OFFER_ENABLED] AND a valid link and code for this store,
 * so a broken config hides the button instead of sharing something broken. Arguments let tests vary each input.
 */
fun isFriendOfferEnabled(
    flag: Boolean = LaunchFlags.FRIEND_OFFER_ENABLED,
    store: FriendOfferStore = friendOfferStore(),
    config: FriendOfferConfig = FriendOfferConfig.DEFAULT,
): Boolean = flag && config.isValid(store)
