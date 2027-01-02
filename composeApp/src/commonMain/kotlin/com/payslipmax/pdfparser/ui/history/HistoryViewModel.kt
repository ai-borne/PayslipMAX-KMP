package com.payslipmax.pdfparser.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.repository.PayslipStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What is open in History. Only ids: the payslips themselves are [PayslipStore]'s. */
data class HistoryUiState(
    /** True for an open year, false for one the officer closed. A year nobody has opened yet is not in it, and is closed. */
    val years: Map<Int, Boolean> = emptyMap(),
    /** False until the stored payslips have been read: before that, "no year is open" would only be a guess. */
    val areYearsKnown: Boolean = false,
    /** The month of the payslip whose page was opened last, like "08/2024". */
    val openedPayslip: String? = null,
) {
    val openYears: Set<Int> = years.filterValues { it }.keys
}

/**
 * Remembers what the officer has opened in History: its years, and a payslip's page (docs/Plan/17 P9). One instance per process (a Koin single,
 * see `historyModule`): a rebuilt app and the iPhone's separate screens all find the same answer.
 */
class HistoryViewModel(
    store: PayslipStore,
) : ViewModel() {
    private val _uiState = MutableStateFlow(HistoryUiState())
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch { store.loadedPayslips.collect(::follow) }
    }

    fun toggleYear(year: Int) = _uiState.update { it.copy(years = it.years + (year to (year !in it.openYears))) }

    fun openPayslip(month: String) = _uiState.update { it.copy(openedPayslip = month) }

    /** Opens the newest year, unless it has been opened or closed already. A year without payslips is forgotten, so it starts afresh if it comes back. */
    private fun follow(payslips: List<ParsedPayslip>) =
        _uiState.update { state ->
            val stored = payslips.map { it.year }.toSet()
            val newest = stored.maxOrNull()?.let { mapOf(it to true) }.orEmpty()
            state.copy(years = newest + state.years.filterKeys { it in stored }, areYearsKnown = true)
        }
}
