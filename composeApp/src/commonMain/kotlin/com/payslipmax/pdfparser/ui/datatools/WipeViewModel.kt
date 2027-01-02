package com.payslipmax.pdfparser.ui.datatools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.repository.DataWiper
import com.payslipmax.pdfparser.repository.WipeResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface WipeUiState {
    data object Idle : WipeUiState

    data object Running : WipeUiState

    data class Ended(val result: WipeResult) : WipeUiState
}

/**
 * Runs the officer's wipe and remembers how it is going (docs/Plan/17 P10). What is erased, and in which order, is [DataWiper]'s. One instance per
 * process (see `dataToolsModule`), so a wipe finishes and its result can be found when Settings closes or Android builds the screens anew.
 */
class WipeViewModel(
    private val wiper: DataWiper,
) : ViewModel() {
    private val _state = MutableStateFlow<WipeUiState>(WipeUiState.Idle)
    val state: StateFlow<WipeUiState> = _state.asStateFlow()

    /** Ignored while a wipe is running. */
    fun wipe() {
        if (_state.value is WipeUiState.Running) return
        _state.value = WipeUiState.Running
        viewModelScope.launch { _state.value = WipeUiState.Ended(wiper.wipe()) }
    }

    /** Puts the result away. A running wipe cannot be put away. */
    fun dismiss() {
        if (_state.value !is WipeUiState.Running) _state.value = WipeUiState.Idle
    }
}
