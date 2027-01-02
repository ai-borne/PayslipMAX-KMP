package com.payslipmax.pdfparser.di

import com.payslipmax.pdfparser.ui.datatools.ReparseViewModel
import com.payslipmax.pdfparser.ui.datatools.SampleDataViewModel
import com.payslipmax.pdfparser.ui.datatools.WipeViewModel
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * Re-parse, wipe and the sample payslips of a test build (docs/Plan/17 P10). Each is a `single`: its job must finish when Settings closes, the app
 * locks or Android builds the screens anew, and the next Settings screen must find it still running, or its result.
 */
fun dataToolsModule(): Module =
    module {
        single { ReparseViewModel(repository = get(), auditHistory = get(), gate = get()) }
        single { WipeViewModel(wiper = get()) }
        single { SampleDataViewModel(repository = get(), gate = get()) }
    }
