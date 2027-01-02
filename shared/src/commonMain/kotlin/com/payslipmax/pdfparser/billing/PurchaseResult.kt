package com.payslipmax.pdfparser.billing

/**
 * How a purchase or a restore ended. It says what to tell the officer and nothing more: it never grants Premium (only the store's own
 * [SubscriptionState] does), and it carries no token, user ID or store text, so none can reach a screen or a log.
 */
sealed class PurchaseResult {
    /** The store confirms that Premium is active. */
    data object Success : PurchaseResult()

    /** The store reported a purchase, but no active Premium came with it. It may arrive later, as a new [SubscriptionState]. */
    data object NotActiveYet : PurchaseResult()

    /** Waiting for a payment app or a parent's approval. */
    data object Pending : PurchaseResult()

    data object UserCancelled : PurchaseResult()

    data class Failed(val reason: PurchaseFailure) : PurchaseResult()
}

enum class PurchaseFailure {
    NO_CONNECTION,

    /** The store has no product or offer to sell. */
    NOT_FOR_SALE,

    /** Purchases are switched off on this phone, for example by Screen Time. */
    NOT_ALLOWED,
    ALREADY_OWNED,
    NOTHING_TO_RESTORE,
    OTHER,
}
