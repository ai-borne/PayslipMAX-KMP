package com.payslipmax.pdfparser.ui.premium

import com.payslipmax.pdfparser.billing.PurchaseFailure
import com.payslipmax.pdfparser.billing.PurchaseResult
import com.payslipmax.pdfparser.ui.theme.AppStrings
import com.payslipmax.pdfparser.ui.theme.AppStringsPremium
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** WHY (docs/Plan/17 P11): after a payment the officer acts on this one line. The wrong one makes them pay twice, or give up on money they spent. */
class PurchaseStatusTest {
    private fun line(
        job: PurchaseJob,
        result: PurchaseResult,
    ) = purchaseStatus(PurchaseUiState.Ended(job, result))?.message

    @Test
    fun eachEndHasItsApprovedLine() {
        val everyFailure = PurchaseFailure.entries.associateWith { PurchaseResult.Failed(it) }
        assertEquals(
            mapOf(
                PurchaseFailure.NO_CONNECTION to AppStringsPremium.purchaseNoConnection,
                PurchaseFailure.NOT_FOR_SALE to AppStringsPremium.premiumNotForSale,
                PurchaseFailure.NOT_ALLOWED to AppStringsPremium.purchasesNotAllowed,
                PurchaseFailure.ALREADY_OWNED to AppStringsPremium.premiumAlreadyOwned,
                PurchaseFailure.NOTHING_TO_RESTORE to AppStringsPremium.purchaseFailed,
                PurchaseFailure.OTHER to AppStringsPremium.purchaseFailed,
            ),
            everyFailure.mapValues { line(PurchaseJob.BUY, it.value) },
        )
        assertEquals(
            mapOf(
                PurchaseFailure.NO_CONNECTION to AppStringsPremium.restoreNoConnection,
                PurchaseFailure.NOT_FOR_SALE to AppStringsPremium.premiumNotForSale,
                PurchaseFailure.NOT_ALLOWED to AppStringsPremium.purchasesNotAllowed,
                PurchaseFailure.ALREADY_OWNED to AppStringsPremium.restoreFailed,
                PurchaseFailure.NOTHING_TO_RESTORE to AppStringsPremium.nothingToRestore,
                PurchaseFailure.OTHER to AppStringsPremium.restoreFailed,
            ),
            everyFailure.mapValues { line(PurchaseJob.RESTORE, it.value) },
        )
    }

    @Test
    fun aPendingOrUnconfirmedPaymentSaysNotToPayAgainAndIsNotShownAsAFailure() =
        listOf(PurchaseResult.Pending to "Please don't pay again.", PurchaseResult.NotActiveYet to "Please don't buy again.").forEach { (result, warning) ->
            PurchaseJob.entries.forEach { job ->
                val status = assertNotNull(purchaseStatus(PurchaseUiState.Ended(job, result)))
                assertEquals(true to true, (warning in status.message) to status.isSuccess, "$job")
                assertNotEquals(AppStrings.statusPurchaseSuccess, status.message, "and not as a success either")
            }
        }

    @Test
    fun aSuccessSaysWhichJobSucceeded() {
        assertEquals(AppStrings.statusPurchaseSuccess, line(PurchaseJob.BUY, PurchaseResult.Success))
        assertEquals(AppStrings.statusRestorePurchasesSuccess, line(PurchaseJob.RESTORE, PurchaseResult.Success))
    }

    @Test
    fun nothingIsSaidBeforeTheEndOrAfterACancel() {
        assertNull(purchaseStatus(PurchaseUiState.Idle))
        assertNull(purchaseStatus(PurchaseUiState.Running(PurchaseJob.BUY)))
        assertNull(line(PurchaseJob.BUY, PurchaseResult.UserCancelled))
    }

    /** A sheet that closed at once tore its own message down: a spinner, then silence. Any other end must stay until it has been read. */
    @Test
    fun onlyASuccessClosesTheSheetAndNotBeforeItCanBeRead() {
        PurchaseJob.entries.forEach { job ->
            assertEquals(SUCCESS_FEEDBACK_VISIBLE_MS, closesAfterMs(PurchaseUiState.Ended(job, PurchaseResult.Success)))
            (PurchaseFailure.entries.map { PurchaseResult.Failed(it) } + PurchaseResult.Pending + PurchaseResult.NotActiveYet).forEach {
                assertNull(closesAfterMs(PurchaseUiState.Ended(job, it)), "$job $it")
            }
        }
        assertNull(closesAfterMs(PurchaseUiState.Running(PurchaseJob.BUY)))
        assertEquals(true, SUCCESS_FEEDBACK_VISIBLE_MS >= 1_000L)
    }
}
