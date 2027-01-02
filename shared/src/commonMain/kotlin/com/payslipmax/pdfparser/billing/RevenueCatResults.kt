package com.payslipmax.pdfparser.billing

import com.revenuecat.purchases.kmp.models.CustomerInfo
import com.revenuecat.purchases.kmp.models.PurchasesErrorCode

// What RevenueCat's answers mean to the app. Pure, so every case is tested without the SDK. Only the code is read, never the message: it is
// written for developers and can hold store details.

/** A purchase the store accepted. Success only when Premium really came with it. */
fun purchaseResultOf(customerInfo: CustomerInfo): PurchaseResult = if (customerInfo.hasPremium()) PurchaseResult.Success else PurchaseResult.NotActiveYet

fun restoreResultOf(customerInfo: CustomerInfo): PurchaseResult =
    if (customerInfo.hasPremium()) PurchaseResult.Success else PurchaseResult.Failed(PurchaseFailure.NOTHING_TO_RESTORE)

private fun CustomerInfo.hasPremium() = mapCustomerInfoToSubscriptionState(this) is SubscriptionState.Active

fun purchaseResultOf(
    code: PurchasesErrorCode,
    userCancelled: Boolean = false,
): PurchaseResult =
    when {
        userCancelled || code == PurchasesErrorCode.PurchaseCancelledError -> PurchaseResult.UserCancelled
        // Not a failure: a payment app (UPI) or a parent still has to approve it.
        code == PurchasesErrorCode.PaymentPendingError -> PurchaseResult.Pending
        else -> PurchaseResult.Failed(failureOf(code))
    }

private fun failureOf(code: PurchasesErrorCode): PurchaseFailure =
    when (code) {
        PurchasesErrorCode.NetworkError,
        PurchasesErrorCode.OfflineConnectionError,
        PurchasesErrorCode.ProductRequestTimedOut,
        PurchasesErrorCode.ApiEndpointBlocked,
        -> PurchaseFailure.NO_CONNECTION

        PurchasesErrorCode.ProductNotAvailableForPurchaseError,
        PurchasesErrorCode.ConfigurationError,
        -> PurchaseFailure.NOT_FOR_SALE

        PurchasesErrorCode.PurchaseNotAllowedError,
        PurchasesErrorCode.InsufficientPermissionsError,
        -> PurchaseFailure.NOT_ALLOWED

        PurchasesErrorCode.ProductAlreadyPurchasedError -> PurchaseFailure.ALREADY_OWNED

        else -> PurchaseFailure.OTHER
    }

/** Reading what is for sale failed, so nothing was bought: it is either the connection or the offer. */
fun offeringsFailureOf(code: PurchasesErrorCode): PurchaseFailure =
    if (failureOf(code) == PurchaseFailure.NO_CONNECTION) PurchaseFailure.NO_CONNECTION else PurchaseFailure.NOT_FOR_SALE
