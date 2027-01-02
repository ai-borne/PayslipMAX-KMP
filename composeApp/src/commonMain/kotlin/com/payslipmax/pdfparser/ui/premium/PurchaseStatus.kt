package com.payslipmax.pdfparser.ui.premium

import com.payslipmax.pdfparser.billing.PurchaseFailure
import com.payslipmax.pdfparser.billing.PurchaseResult
import com.payslipmax.pdfparser.ui.screens.BackupStatus
import com.payslipmax.pdfparser.ui.theme.AppStrings
import com.payslipmax.pdfparser.ui.theme.AppStringsPremium

// What the upgrade sheet says and does when a purchase or a restore has ended. Pure, so each case is tested without the sheet's window.

/** How long a success stays on screen before the sheet closes itself. Closed at once, the message was never seen: a spinner, then silence. */
internal const val SUCCESS_FEEDBACK_VISIBLE_MS = 1_500L

/** When the sheet closes itself, or null when it stays: every end but a success has a line to read and something to do. */
internal fun closesAfterMs(state: PurchaseUiState): Long? =
    SUCCESS_FEEDBACK_VISIBLE_MS.takeIf { state is PurchaseUiState.Ended && state.result == PurchaseResult.Success }

/** The line under the buttons, or null when there is nothing to say. Always our own words, never the store's. */
internal fun purchaseStatus(state: PurchaseUiState): BackupStatus? {
    val (job, result) = state as? PurchaseUiState.Ended ?: return null
    val isBuying = job == PurchaseJob.BUY
    return when (result) {
        PurchaseResult.UserCancelled -> null
        PurchaseResult.Success -> calm(if (isBuying) AppStrings.statusPurchaseSuccess else AppStrings.statusRestorePurchasesSuccess)
        PurchaseResult.Pending -> calm(AppStringsPremium.purchasePending)
        PurchaseResult.NotActiveYet -> calm(AppStringsPremium.purchaseNotActiveYet)
        is PurchaseResult.Failed -> BackupStatus(if (isBuying) buyingFailed(result.reason) else restoringFailed(result.reason), isSuccess = false)
    }
}

/** Not in the colour of an error: nothing has failed. */
private fun calm(message: String) = BackupStatus(message, isSuccess = true)

private fun buyingFailed(reason: PurchaseFailure): String =
    when (reason) {
        PurchaseFailure.NO_CONNECTION -> AppStringsPremium.purchaseNoConnection
        PurchaseFailure.NOT_FOR_SALE -> AppStringsPremium.premiumNotForSale
        PurchaseFailure.NOT_ALLOWED -> AppStringsPremium.purchasesNotAllowed
        PurchaseFailure.ALREADY_OWNED -> AppStringsPremium.premiumAlreadyOwned
        PurchaseFailure.NOTHING_TO_RESTORE, PurchaseFailure.OTHER -> AppStringsPremium.purchaseFailed
    }

private fun restoringFailed(reason: PurchaseFailure): String =
    when (reason) {
        PurchaseFailure.NO_CONNECTION -> AppStringsPremium.restoreNoConnection
        PurchaseFailure.NOT_FOR_SALE -> AppStringsPremium.premiumNotForSale
        PurchaseFailure.NOT_ALLOWED -> AppStringsPremium.purchasesNotAllowed
        PurchaseFailure.NOTHING_TO_RESTORE -> AppStringsPremium.nothingToRestore
        // "You already have Premium, tap Restore" would send the officer round in a circle here.
        PurchaseFailure.ALREADY_OWNED, PurchaseFailure.OTHER -> AppStringsPremium.restoreFailed
    }
