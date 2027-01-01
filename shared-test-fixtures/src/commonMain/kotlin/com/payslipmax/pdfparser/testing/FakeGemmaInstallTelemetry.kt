package com.payslipmax.pdfparser.testing

import com.payslipmax.pdfparser.insights.gemma.BaseModelInstallState
import com.payslipmax.pdfparser.telemetry.GemmaInstallTelemetry

/** Records what the model download reports and whether the officer allows it. */
class FakeGemmaInstallTelemetry : GemmaInstallTelemetry {
    var isEnabled = true
        private set
    val trackedStates = mutableListOf<BaseModelInstallState>()
    val loggedEvents = mutableListOf<Pair<String, Map<String, String>?>>()

    override fun setTelemetryEnabled(enabled: Boolean) {
        isEnabled = enabled
    }

    override fun logEvent(
        name: String,
        params: Map<String, String>?,
    ) {
        loggedEvents.add(Pair(name, params))
    }

    override fun trackInstallState(state: BaseModelInstallState) {
        trackedStates.add(state)
    }
}
