package com.payslipmax.pdfparser.ui

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.insights.gemma.BaseModelInstallState
import com.payslipmax.pdfparser.insights.gemma.GemmaBaseModelInstaller
import com.payslipmax.pdfparser.insights.gemma.GemmaModelStorageManager
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Persists the user's choice to enable or disable telemetry collection.
 */
fun PayslipViewModel.setTelemetryEnabled(enabled: Boolean) {
    viewModelScope.launch {
        val current = repository.getSettings() ?: com.payslipmax.pdfparser.database.AppSettingsEntity()
        repository.saveSettings(current.copy(isTelemetryEnabled = enabled))
    }
}

/**
 * Tier 6's base model is a mandatory, free-for-all background install: it fires on every launch.
 * Re-checks [GemmaModelStorageManager.verifyModelFile] on every init (not
 * just first-ever launch): a previously-installed model that's missing or fails validation (OS
 * storage cleanup, user clears app storage, partial delivery) is treated exactly like "not yet
 * installed" and re-triggers [GemmaBaseModelInstaller.install], closing the gap where a
 * corrupted/cleared model would otherwise silently leave Tier 6 dead forever.
 */
internal fun PayslipViewModel.installGemmaBaseModel() {
    viewModelScope.launch {
        gemmaBaseModelInstaller.state.collect { installState ->
            gemmaInstallTelemetry.trackInstallState(installState)
            _uiState.update { it.applyInstallState(installState) }
        }
    }
    viewModelScope.launch {
        val installedPath = com.payslipmax.pdfparser.insights.gemma.resolveInstalledGemmaModelPath()
        val alreadyReady =
            if (installedPath != null) {
                gemmaModelStorage.verifyModelFile(installedPath).isReady
            } else {
                gemmaModelStorage.verifyModelFile(gemmaModelStorage.getRecommendedModelFileName()).isReady
            }
        if (!alreadyReady) {
            gemmaBaseModelInstaller.install()
        }
    }
}

/**
 * Initiates or resumes the offline Gemma base model download (e.g. when paused waiting for Wi-Fi,
 * invoking Play Core's cellular consent flow or re-requesting fetch).
 */
fun PayslipViewModel.resumeModelDownload() {
    _uiState.update { it.copy(isModelBannerDismissed = false) }
    viewModelScope.launch {
        gemmaBaseModelInstaller.install()
    }
}

/**
 * Dismisses the offline model download banner for the current session.
 */
fun PayslipViewModel.dismissModelBanner() {
    _uiState.update { it.copy(isModelBannerDismissed = true) }
}

/**
 * Developer Sandbox helper to simulate an offline model download failure.
 */
fun PayslipViewModel.simulateGemmaDownloadFailure(errorMessage: String = "Asset pack download failed (error code 1)") {
    _uiState.update {
        it.copy(
            isDownloadingModel = false,
            isWaitingForWifi = false,
            modelDownloadError = errorMessage,
            isModelBannerDismissed = false,
        )
    }
}

/**
 * Developer Sandbox helper to simulate offline model download paused waiting for Wi-Fi.
 */
fun PayslipViewModel.simulateGemmaWaitingForWifi() {
    _uiState.update {
        it.copy(
            isDownloadingModel = false,
            isWaitingForWifi = true,
            modelDownloadError = null,
            isModelBannerDismissed = false,
        )
    }
}

private fun PayslipUiState.applyInstallState(installState: BaseModelInstallState): PayslipUiState =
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

internal fun PayslipViewModel.observeSettings() {
    var isFirstSettingsLoad = true
    var previousPremiumEnabled = false
    viewModelScope.launch {
        repository.getSettingsFlow().collect { settings ->
            val isPremium = settings?.isPremiumEnabled ?: false
            val isTelemetry = settings?.isTelemetryEnabled ?: true
            gemmaInstallTelemetry.setTelemetryEnabled(isTelemetry)
            _uiState.update { state ->
                val isLocked =
                    if (isFirstSettingsLoad) {
                        isFirstSettingsLoad = false
                        settings?.isLockEnabled ?: false
                    } else {
                        state.isAppLocked && (settings?.isLockEnabled ?: false)
                    }
                state.copy(
                    isPremiumEnabled = isPremium,
                    appTheme = settings?.appTheme ?: "system",
                    isLockEnabled = settings?.isLockEnabled ?: false,
                    appPinHash = settings?.appPinHash ?: "",
                    profileName = settings?.profileName ?: "",
                    profileCdaNumber = settings?.profileCdaNumber ?: "",
                    profilePanNumber = settings?.profilePanNumber ?: "",
                    isAppLocked = isLocked,
                    isTelemetryEnabled = isTelemetry,
                )
            }
            previousPremiumEnabled = isPremium
        }
    }
}
