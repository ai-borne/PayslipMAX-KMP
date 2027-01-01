package com.payslipmax.pdfparser.testing

import com.payslipmax.pdfparser.insights.gemma.BaseModelInstallState
import com.payslipmax.pdfparser.insights.gemma.GemmaBaseModelInstaller
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The store's side of the AI model download: counts how often the app asks for it ([onInstall] runs each time) and reports what a test [emit]s. */
class FakeGemmaBaseModelInstaller(
    private val onInstall: () -> Unit = {},
) : GemmaBaseModelInstaller {
    private val _state = MutableStateFlow<BaseModelInstallState>(BaseModelInstallState.NotStarted)
    override val state: StateFlow<BaseModelInstallState> = _state.asStateFlow()
    var installs = 0
        private set

    override suspend fun install() {
        installs++
        onInstall()
    }

    fun emit(state: BaseModelInstallState) {
        _state.value = state
    }
}
