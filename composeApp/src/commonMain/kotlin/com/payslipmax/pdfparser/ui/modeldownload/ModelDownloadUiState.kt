package com.payslipmax.pdfparser.ui.modeldownload

import com.payslipmax.pdfparser.insights.gemma.BaseModelInstallState

/**
 * What the download banner draws. [modelDownloadError] is the store's own text and may hold a path: the banner only asks whether there is
 * one and shows a fixed sentence. Never show, log or report it.
 */
data class ModelDownloadUiState(
    val isDownloadingModel: Boolean = false,
    val isWaitingForWifi: Boolean = false,
    val modelDownloadProgress: Float = 0f,
    val modelDownloadError: String? = null,
    val isModelBannerDismissed: Boolean = false,
)

internal fun ModelDownloadUiState.applyInstallState(installState: BaseModelInstallState): ModelDownloadUiState =
    when (installState) {
        is BaseModelInstallState.NotStarted ->
            copy(isDownloadingModel = false, isWaitingForWifi = false)
        is BaseModelInstallState.Downloading ->
            copy(
                isDownloadingModel = true,
                isWaitingForWifi = false,
                modelDownloadProgress = installState.progress,
                modelDownloadError = null,
            )
        is BaseModelInstallState.NeedsUserConfirmation ->
            copy(isDownloadingModel = false, isWaitingForWifi = true, modelDownloadError = null)
        is BaseModelInstallState.Installed ->
            copy(
                isDownloadingModel = false,
                isWaitingForWifi = false,
                modelDownloadProgress = 1f,
                modelDownloadError = null,
            )
        is BaseModelInstallState.Failed ->
            copy(
                isDownloadingModel = false,
                isWaitingForWifi = false,
                modelDownloadError = installState.message,
            )
    }
