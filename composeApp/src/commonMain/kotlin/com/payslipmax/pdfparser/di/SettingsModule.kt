package com.payslipmax.pdfparser.di

import com.payslipmax.pdfparser.telemetry.GemmaInstallTelemetry
import com.payslipmax.pdfparser.telemetry.provideGemmaInstallTelemetry
import com.payslipmax.pdfparser.ui.settings.PreferencesViewModel
import org.koin.core.module.Module
import org.koin.dsl.module

/** Theme, telemetry choice and profile (docs/Plan/17 P5), over the shared module's `AppSettingsStore`. */
fun settingsModule(): Module =
    module {
        // A `single`: it remembers the telemetry opt-out itself, so Settings and the model download must hold the same one.
        single<GemmaInstallTelemetry> { provideGemmaInstallTelemetry() }
        // A `single`: every screen reads it, and on iOS each pushed screen would otherwise load a copy of its own, in the wrong theme at first.
        single { PreferencesViewModel(settingsStore = get(), installTelemetry = get()) }
    }
