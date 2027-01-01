package com.payslipmax.pdfparser.ui.modeldownload

import com.payslipmax.pdfparser.insights.gemma.GemmaBaseModelInstaller
import com.payslipmax.pdfparser.insights.gemma.GemmaModelFileOps
import com.payslipmax.pdfparser.insights.gemma.GemmaModelStorageManager
import com.payslipmax.pdfparser.telemetry.GemmaInstallTelemetry
import com.payslipmax.pdfparser.testing.FakeGemmaBaseModelInstaller
import com.payslipmax.pdfparser.testing.FakeGemmaInstallTelemetry

/** The app's one model download over a fake store, on a phone that can run the model and has it only if [modelIsOnThePhone]. */
fun testModelDownload(
    installer: GemmaBaseModelInstaller = FakeGemmaBaseModelInstaller(),
    telemetry: GemmaInstallTelemetry = FakeGemmaInstallTelemetry(),
    modelIsOnThePhone: Boolean = false,
): ModelDownloadViewModel {
    val files =
        object : GemmaModelFileOps {
            override fun exists(path: String) = modelIsOnThePhone
        }
    return ModelDownloadViewModel(installer, GemmaModelStorageManager(storageDir = { "/models" }, fileOps = files, isDeviceSupported = { true }), telemetry)
}
