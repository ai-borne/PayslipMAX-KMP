package com.payslipmax.pdfparser.di

import com.payslipmax.pdfparser.ui.corrections.CorrectionSessionViewModel
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * The corrections being made (docs/Plan/17 P8). A `single`, although only the payslip page edits: Android builds that page anew on a dark-mode
 * switch and must find the edits again, the iPhone's swipe guard asks from outside the page, and a save that has started must finish without it.
 */
fun correctionModule(): Module =
    module {
        single { CorrectionSessionViewModel(repository = get(), store = get(), auditHistory = get(), gate = get()) }
    }
