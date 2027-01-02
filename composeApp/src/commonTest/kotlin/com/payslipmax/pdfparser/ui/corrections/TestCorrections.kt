package com.payslipmax.pdfparser.ui.corrections

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.repository.StoredDataGate
import com.payslipmax.pdfparser.ui.PayslipViewModel
import kotlinx.coroutines.cancel
import kotlinx.coroutines.job
import org.koin.core.module.Module
import org.koin.dsl.module

/** The corrections of the payslips this view model shows, for a test that draws the payslip page or the whole app. They end with the view model. */
fun PayslipViewModel.testCorrections(gate: StoredDataGate = StoredDataGate()): CorrectionSessionViewModel =
    CorrectionSessionViewModel(repository, payslipStore, auditHistory, gate).also { corrections ->
        viewModelScope.coroutineContext.job.invokeOnCompletion { corrections.viewModelScope.cancel() }
    }

/** The same for Koin, where `App` and the payslip page find them. Built when first asked for, so a test may declare it before its view model. */
fun correctionsTestModule(viewModel: () -> PayslipViewModel): Module = module { single { viewModel().testCorrections() } }
