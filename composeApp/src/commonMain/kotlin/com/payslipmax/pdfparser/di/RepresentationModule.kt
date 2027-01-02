package com.payslipmax.pdfparser.di

import com.payslipmax.pdfparser.repository.DataWiper
import com.payslipmax.pdfparser.ui.representation.RepresentationViewModel
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * The representation letters. A `single`, although only one screen uses it: what it holds must outlive a visit. A save that has started
 * finishes after the screen closes, and the next visit shows the letters at once instead of "no discrepancies" (docs/Plan/17 P4).
 */
fun representationModule(): Module =
    module {
        single { RepresentationViewModel(repository = get(), wipes = get<DataWiper>().wipes) }
    }
