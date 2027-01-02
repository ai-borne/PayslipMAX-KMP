package com.payslipmax.pdfparser.ui.premium

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.billing.BillingManager
import com.payslipmax.pdfparser.billing.BillingSource
import com.payslipmax.pdfparser.billing.PurchaseFailure
import com.payslipmax.pdfparser.billing.PurchaseResult
import com.payslipmax.pdfparser.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class PurchaseJob { BUY, RESTORE }

sealed interface PurchaseUiState {
    data object Idle : PurchaseUiState

    data class Running(val job: PurchaseJob) : PurchaseUiState

    data class Ended(val job: PurchaseJob, val result: PurchaseResult) : PurchaseUiState
}

/**
 * Runs one purchase or restore at a time (docs/Plan/17 P11). It opens nothing: Premium follows the store's own state, which is
 * [com.payslipmax.pdfparser.subscription.SubscriptionManager]'s to read. One instance per process (see `premiumModule`), so a purchase finishes and
 * its result can be found when the sheet closes or Android builds the screens anew.
 *
 * There is no time limit: a store that never answers keeps the next try blocked until the app restarts, because a second try could pay twice.
 */
class PurchaseViewModel(
    private val billing: BillingSource,
) : ViewModel() {
    private val _state = MutableStateFlow<PurchaseUiState>(PurchaseUiState.Idle)
    val state: StateFlow<PurchaseUiState> = _state.asStateFlow()

    fun buy() = run(PurchaseJob.BUY) { launchBillingFlow() }

    fun restore() = run(PurchaseJob.RESTORE) { restorePurchases() }

    /** Puts the result away. A running purchase or restore cannot be put away. */
    fun dismiss() {
        if (_state.value !is PurchaseUiState.Running) _state.value = PurchaseUiState.Idle
    }

    /** Ignored while one is running. */
    private fun run(
        job: PurchaseJob,
        ask: suspend BillingManager.() -> PurchaseResult,
    ) {
        if (_state.value is PurchaseUiState.Running) return
        _state.value = PurchaseUiState.Running(job)
        viewModelScope.launch {
            val result = answerTo(job, ask)
            _state.value = if (result == PurchaseResult.UserCancelled) PurchaseUiState.Idle else PurchaseUiState.Ended(job, result)
        }
    }

    private suspend fun answerTo(
        job: PurchaseJob,
        ask: suspend BillingManager.() -> PurchaseResult,
    ): PurchaseResult =
        try {
            billing.current().ask()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The type only: the store's message can hold details of the purchase.
            Logger.e("PurchaseViewModel", "$job failed: ${e::class.simpleName}")
            PurchaseResult.Failed(PurchaseFailure.OTHER)
        }
}
