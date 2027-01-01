package com.payslipmax.pdfparser.ui.modeldownload

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import org.koin.compose.koinInject

/**
 * Asks for the AI model once each time the app opens: at launch, and again when Android recreates the activity. That second call is the retry
 * a failed or paused download gets without a tap, and the model itself cannot give it, because it is built only once per process.
 */
@Composable
internal fun StartModelDownload(modelDownload: ModelDownloadViewModel = koinInject()) {
    LaunchedEffect(modelDownload) { modelDownload.ensureModelInstalled() }
}
