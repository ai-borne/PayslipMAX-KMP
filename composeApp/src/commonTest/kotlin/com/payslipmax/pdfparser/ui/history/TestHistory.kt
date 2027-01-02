package com.payslipmax.pdfparser.ui.history

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.ui.PayslipViewModel
import kotlinx.coroutines.cancel
import kotlinx.coroutines.job
import org.koin.core.module.Module
import org.koin.dsl.module

/** What is open in History, over this view model's payslips; [openedPayslip] is the month of a page already opened. It ends with the view model. */
fun PayslipViewModel.testHistory(openedPayslip: String? = null): HistoryViewModel =
    HistoryViewModel(payslipStore).also { history ->
        openedPayslip?.let(history::openPayslip)
        viewModelScope.coroutineContext.job.invokeOnCompletion { history.viewModelScope.cancel() }
    }

/** The same for Koin, where `App`, History and the payslip page find it. Built when first asked for, so a test may declare it before its view model. */
fun historyTestModule(viewModel: () -> PayslipViewModel): Module = module { single { viewModel().testHistory() } }
