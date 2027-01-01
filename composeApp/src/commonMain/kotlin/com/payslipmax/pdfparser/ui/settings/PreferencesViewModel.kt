package com.payslipmax.pdfparser.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.telemetry.GemmaInstallTelemetry
import com.payslipmax.pdfparser.ui.screens.sanitizeProfileInputs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The officer's theme, telemetry choice and typed profile. No defaults here: the settings row has them. */
data class PreferencesUiState(
    val appTheme: String,
    val isTelemetryEnabled: Boolean,
    val profileName: String,
    val profileCdaNumber: String,
    val profilePanNumber: String,
)

/**
 * Theme, telemetry choice and profile (docs/Plan/17 P5). Every screen shares one, already loaded: on iOS each pushed screen is a tree of
 * its own, and a new model there would show the phone's theme and the PDF's officer details first and change them a moment later.
 *
 * Both apps build it at launch, before anything else, because building it is what applies a stored telemetry opt-out.
 */
class PreferencesViewModel(
    internal val settingsStore: AppSettingsStore,
    internal val installTelemetry: GemmaInstallTelemetry,
) : ViewModel() {
    private val _uiState = MutableStateFlow(AppSettingsEntity().toPreferences())
    val uiState: StateFlow<PreferencesUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settingsStore.settings.collect { settings ->
                installTelemetry.setTelemetryEnabled(settings.isTelemetryEnabled)
                _uiState.value = settings.toPreferences()
            }
        }
    }

    fun setAppTheme(theme: String) = save { it.copy(appTheme = theme) }

    fun setTelemetryEnabled(enabled: Boolean) = save { it.copy(isTelemetryEnabled = enabled) }

    fun updateProfileOverrides(
        name: String,
        cda: String,
        pan: String,
    ) {
        val (cleanName, cleanCda, cleanPan) = sanitizeProfileInputs(name, cda, pan)
        save { it.copy(profileName = cleanName, profileCdaNumber = cleanCda, profilePanNumber = cleanPan) }
    }

    private fun save(change: (AppSettingsEntity) -> AppSettingsEntity) {
        viewModelScope.launch { settingsStore.update(change) }
    }
}

private fun AppSettingsEntity.toPreferences() = PreferencesUiState(appTheme, isTelemetryEnabled, profileName, profileCdaNumber, profilePanNumber)
