package com.payslipmax.pdfparser.ui.platform

/** Which store this build is distributed through; the Friend Offer link, code wording and renewal terms differ per store. */
enum class FriendOfferStore { PLAY, APP_STORE }

/** The store of the running build. The only platform-specific piece of the Friend Offer feature. */
expect fun friendOfferStore(): FriendOfferStore
