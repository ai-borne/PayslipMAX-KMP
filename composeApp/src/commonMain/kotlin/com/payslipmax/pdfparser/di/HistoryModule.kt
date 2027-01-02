package com.payslipmax.pdfparser.di

import com.payslipmax.pdfparser.ui.history.HistoryViewModel
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * What is open in History (docs/Plan/17 P9). A `single`: Android builds the app's screens anew on a dark-mode switch and must find the closed years
 * and the open payslip again, and on the iPhone the payslip page is a screen of its own that must show what History opened.
 */
fun historyModule(): Module =
    module {
        single { HistoryViewModel(store = get()) }
    }
