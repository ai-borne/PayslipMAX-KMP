package com.payslipmax.pdfparser.ui.datatools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.logging.Logger
import com.payslipmax.pdfparser.repository.AuditHistoryUpdater
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.repository.ReparseSummary
import com.payslipmax.pdfparser.repository.StoredDataGate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface ReparseUiState {
    data object Idle : ReparseUiState

    data object Running : ReparseUiState

    /** Every payslip was tried. One that could not be read, for example with a wrong password, is kept as it was. */
    data class Done(val summary: ReparseSummary) : ReparseUiState

    /** The run broke off. The payslips it had already read again are stored, the others are as they were. */
    data object Failed : ReparseUiState
}

/**
 * Reads every stored payslip again with the current parser and remembers how that is going (docs/Plan/17 P10). One instance per process (see
 * `dataToolsModule`), so the run finishes and its result can be found when Settings closes or Android builds the screens anew.
 */
class ReparseViewModel(
    private val repository: PayslipRepository,
    private val auditHistory: AuditHistoryUpdater,
    private val gate: StoredDataGate,
) : ViewModel() {
    private val _state = MutableStateFlow<ReparseUiState>(ReparseUiState.Idle)
    val state: StateFlow<ReparseUiState> = _state.asStateFlow()

    /** Ignored while a run is going. The [password] is handed to the parser and kept nowhere. */
    fun reparse(password: String) {
        if (_state.value is ReparseUiState.Running) return
        _state.value = ReparseUiState.Running
        viewModelScope.launch { _state.value = run(password) }
    }

    /** Puts the result away. A run cannot be put away. */
    fun dismiss() {
        if (_state.value !is ReparseUiState.Running) _state.value = ReparseUiState.Idle
    }

    private suspend fun run(password: String): ReparseUiState =
        try {
            gate.job {
                try {
                    ReparseUiState.Done(repository.reparseAllPayslips(password))
                } finally {
                    // Also after a run that broke off: what it had stored by then must reach Pay Audit.
                    auditHistory.refresh()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The type only: a message can quote a payslip (docs/Plan/14a P10).
            Logger.e("ReparseViewModel", "Re-parsing failed: ${e::class.simpleName}")
            ReparseUiState.Failed
        }
}
