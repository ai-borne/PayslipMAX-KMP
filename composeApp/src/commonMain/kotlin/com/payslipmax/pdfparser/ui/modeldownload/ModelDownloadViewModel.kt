package com.payslipmax.pdfparser.ui.modeldownload

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.insights.gemma.GemmaBaseModelInstaller
import com.payslipmax.pdfparser.insights.gemma.GemmaModelStorageManager
import com.payslipmax.pdfparser.insights.gemma.resolveInstalledGemmaModelPath
import com.payslipmax.pdfparser.telemetry.GemmaInstallTelemetry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Follows the download of the Tier 6 AI model for the whole app (docs/Plan/17 P6): one instance per process, so each state is reported once
 * however often Android recreates the activity. The model is a mandatory, free-for-all background install.
 */
class ModelDownloadViewModel(
    internal val installer: GemmaBaseModelInstaller,
    private val modelStorage: GemmaModelStorageManager,
    internal val installTelemetry: GemmaInstallTelemetry,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ModelDownloadUiState())
    val uiState: StateFlow<ModelDownloadUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            installer.state.collect { installState ->
                installTelemetry.trackInstallState(installState)
                _uiState.update { it.applyInstallState(installState) }
            }
        }
    }

    /**
     * Asks for the model unless it is on the phone and usable. Called each time the app opens, not just the first time: a model that is
     * missing or unusable (storage clean-up, cleared app storage, a failed or paused download) is asked for again, where it would
     * otherwise leave Tier 6 dead forever.
     */
    fun ensureModelInstalled() {
        viewModelScope.launch {
            val path = resolveInstalledGemmaModelPath() ?: modelStorage.getRecommendedModelFileName()
            if (!modelStorage.verifyModelFile(path).isReady) installer.install()
        }
    }

    /** Starts or resumes the download by the officer's tap, for example while it waits for Wi-Fi: the store then asks about mobile data. */
    fun resumeModelDownload() {
        _uiState.update { it.copy(isModelBannerDismissed = false) }
        viewModelScope.launch { installer.install() }
    }

    /** Hides the banner until [resumeModelDownload] or a fresh start of the app. The download goes on. */
    fun dismissModelBanner() {
        _uiState.update { it.copy(isModelBannerDismissed = true) }
    }

    /** Developer Sandbox: shows the banner as after a failed download. */
    fun simulateGemmaDownloadFailure(errorMessage: String = "Asset pack download failed (error code 1)") {
        _uiState.update {
            it.copy(
                isDownloadingModel = false,
                isWaitingForWifi = false,
                modelDownloadError = errorMessage,
                isModelBannerDismissed = false,
            )
        }
    }

    /** Developer Sandbox: shows the banner as while the download waits for Wi-Fi. */
    fun simulateGemmaWaitingForWifi() {
        _uiState.update {
            it.copy(
                isDownloadingModel = false,
                isWaitingForWifi = true,
                modelDownloadError = null,
                isModelBannerDismissed = false,
            )
        }
    }
}
