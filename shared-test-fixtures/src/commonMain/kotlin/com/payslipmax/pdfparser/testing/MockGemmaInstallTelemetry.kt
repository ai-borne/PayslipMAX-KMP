package com.payslipmax.pdfparser.testing

import com.payslipmax.pdfparser.telemetry.BaseGemmaInstallTelemetry

/** The app's own reporting rules (opt-out, waiting for the stored choice, progress steps), with a list in place of Firebase. */
class MockGemmaInstallTelemetry : BaseGemmaInstallTelemetry() {
    val loggedEvents = mutableListOf<Pair<String, Map<String, String>?>>()
    var isTelemetryEnabledState = true

    override fun onTelemetryEnabledChanged(enabled: Boolean) {
        isTelemetryEnabledState = enabled
    }

    override fun logEvent(
        name: String,
        params: Map<String, String>?,
    ) {
        loggedEvents.add(Pair(name, params))
    }
}
