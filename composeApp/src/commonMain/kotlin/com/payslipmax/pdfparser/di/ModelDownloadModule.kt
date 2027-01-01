package com.payslipmax.pdfparser.di

import com.payslipmax.pdfparser.insights.gemma.DefaultGemmaModelFileOps
import com.payslipmax.pdfparser.insights.gemma.GemmaBaseModelInstaller
import com.payslipmax.pdfparser.insights.gemma.GemmaModelFileOps
import com.payslipmax.pdfparser.insights.gemma.GemmaModelStorageManager
import com.payslipmax.pdfparser.insights.gemma.provideGemmaBaseModelInstaller
import com.payslipmax.pdfparser.ui.modeldownload.ModelDownloadViewModel
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * The AI model download (docs/Plan/17 P6). Nothing here is built when Koin starts: on Android the store's mobile data question needs
 * `MainActivity`'s handler first, and a stored telemetry opt-out is applied before the download is watched.
 */
fun modelDownloadModule(): Module =
    module {
        // A `single`: the iOS installer reports through process-wide statics, so a second one would cut off the first.
        single<GemmaBaseModelInstaller> { provideGemmaBaseModelInstaller() }
        // `factory`: they hold no state, there is nothing to share.
        factory<GemmaModelFileOps> { DefaultGemmaModelFileOps }
        factory { GemmaModelStorageManager(fileOps = get()) }
        // A `single`: Android asks for it again with every recreated activity, and two would each report the same install. The download also
        // outlives every screen and the lock, and a dismissed banner stays dismissed for as long as this lives.
        single { ModelDownloadViewModel(installer = get(), modelStorage = get(), installTelemetry = get()) }
    }
