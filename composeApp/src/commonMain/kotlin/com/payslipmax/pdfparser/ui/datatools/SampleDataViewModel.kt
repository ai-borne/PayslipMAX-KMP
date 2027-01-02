package com.payslipmax.pdfparser.ui.datatools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.logging.Logger
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.repository.StoredDataGate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Fills a test build with made-up payslips in place of what is stored (docs/Plan/17 P10). The PIN and every other setting stay. */
class SampleDataViewModel(
    private val repository: PayslipRepository,
    private val gate: StoredDataGate,
) : ViewModel() {
    private val _hasFailed = MutableStateFlow(false)

    /** The last try did not work. */
    val hasFailed: StateFlow<Boolean> = _hasFailed.asStateFlow()

    fun fill() {
        viewModelScope.launch {
            _hasFailed.value =
                try {
                    gate.job {
                        repository.clearAll()
                        repository.seedMockData()
                    }
                    false
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Logger.e("SampleDataViewModel", "Storing the sample payslips failed: ${e::class.simpleName}")
                    true
                }
        }
    }
}
