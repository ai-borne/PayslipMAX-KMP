package com.payslipmax.pdfparser.billing

import com.payslipmax.pdfparser.billing.PurchaseFailure.ALREADY_OWNED
import com.payslipmax.pdfparser.billing.PurchaseFailure.NOT_ALLOWED
import com.payslipmax.pdfparser.billing.PurchaseFailure.NOT_FOR_SALE
import com.payslipmax.pdfparser.billing.PurchaseFailure.NO_CONNECTION
import com.payslipmax.pdfparser.billing.PurchaseFailure.OTHER
import com.revenuecat.purchases.kmp.models.PurchasesErrorCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** WHY (docs/Plan/17 P11, S6 and S7): the officer reads a line that fits what happened, and a code nobody thought of still gets a safe one. */
class RevenueCatResultsTest {
    private val named =
        mapOf(
            PurchasesErrorCode.NetworkError to NO_CONNECTION,
            PurchasesErrorCode.OfflineConnectionError to NO_CONNECTION,
            PurchasesErrorCode.ProductRequestTimedOut to NO_CONNECTION,
            PurchasesErrorCode.ApiEndpointBlocked to NO_CONNECTION,
            PurchasesErrorCode.ProductNotAvailableForPurchaseError to NOT_FOR_SALE,
            PurchasesErrorCode.ConfigurationError to NOT_FOR_SALE,
            PurchasesErrorCode.PurchaseNotAllowedError to NOT_ALLOWED,
            PurchasesErrorCode.InsufficientPermissionsError to NOT_ALLOWED,
            PurchasesErrorCode.ProductAlreadyPurchasedError to ALREADY_OWNED,
        )

    @Test
    fun everyCodeOfTheStoreHasOneMeaning() =
        PurchasesErrorCode.entries.forEach { code ->
            val expected =
                when (code) {
                    PurchasesErrorCode.PaymentPendingError -> PurchaseResult.Pending
                    PurchasesErrorCode.PurchaseCancelledError -> PurchaseResult.UserCancelled
                    else -> PurchaseResult.Failed(named[code] ?: OTHER)
                }
            assertEquals(expected, purchaseResultOf(code), "$code")
        }

    @Test
    fun aClosedPaymentWindowIsACancelWhateverTheCodeSays() =
        PurchasesErrorCode.entries.forEach { assertEquals(PurchaseResult.UserCancelled, purchaseResultOf(it, userCancelled = true), "$it") }

    /** Nothing was bought when only the offer could not be read, so "if you were charged" would frighten for nothing. */
    @Test
    fun anOfferThatCannotBeReadIsTheConnectionOrTheOffer() =
        PurchasesErrorCode.entries.forEach { code ->
            assertEquals(if (named[code] == NO_CONNECTION) NO_CONNECTION else NOT_FOR_SALE, offeringsFailureOf(code), "$code")
        }

    @Test
    fun theMapAboveNamesOnlyCodesThatExist() = assertTrue(PurchasesErrorCode.entries.containsAll(named.keys))
}
