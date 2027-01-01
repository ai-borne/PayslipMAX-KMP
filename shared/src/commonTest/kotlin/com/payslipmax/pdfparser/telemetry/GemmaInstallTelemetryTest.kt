package com.payslipmax.pdfparser.telemetry

import com.payslipmax.pdfparser.insights.gemma.BaseModelInstallState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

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

class GemmaInstallTelemetryTest {
    @Test
    fun testDownloadingThrottling() {
        val telemetry = MockGemmaInstallTelemetry()
        telemetry.setTelemetryEnabled(true)

        // Progress: 0.0f
        telemetry.trackInstallState(BaseModelInstallState.Downloading(0.0f))
        assertEquals(1, telemetry.loggedEvents.size)
        assertEquals("gemma_install_progress", telemetry.loggedEvents[0].first)
        assertEquals("0%", telemetry.loggedEvents[0].second?.get("progress"))

        // Progress: 0.10f (no new event)
        telemetry.trackInstallState(BaseModelInstallState.Downloading(0.10f))
        assertEquals(1, telemetry.loggedEvents.size)

        // Progress: 0.24f (no new event)
        telemetry.trackInstallState(BaseModelInstallState.Downloading(0.24f))
        assertEquals(1, telemetry.loggedEvents.size)

        // Progress: 0.25f (new event for 25%)
        telemetry.trackInstallState(BaseModelInstallState.Downloading(0.25f))
        assertEquals(2, telemetry.loggedEvents.size)
        assertEquals("gemma_install_progress", telemetry.loggedEvents[1].first)
        assertEquals("25%", telemetry.loggedEvents[1].second?.get("progress"))

        // Progress: 0.49f (no new event)
        telemetry.trackInstallState(BaseModelInstallState.Downloading(0.49f))
        assertEquals(2, telemetry.loggedEvents.size)

        // Progress: 0.50f (new event for 50%)
        telemetry.trackInstallState(BaseModelInstallState.Downloading(0.50f))
        assertEquals(3, telemetry.loggedEvents.size)
        assertEquals("50%", telemetry.loggedEvents[2].second?.get("progress"))

        // Progress: 0.75f (new event for 75%)
        telemetry.trackInstallState(BaseModelInstallState.Downloading(0.75f))
        assertEquals(4, telemetry.loggedEvents.size)
        assertEquals("75%", telemetry.loggedEvents[3].second?.get("progress"))

        // Progress: 0.90f (no new event)
        telemetry.trackInstallState(BaseModelInstallState.Downloading(0.90f))
        assertEquals(4, telemetry.loggedEvents.size)
    }

    @Test
    fun testInstalledSuccess() {
        val telemetry = MockGemmaInstallTelemetry()
        telemetry.setTelemetryEnabled(true)
        telemetry.trackInstallState(BaseModelInstallState.Installed("/path/to/model"))
        assertEquals(1, telemetry.loggedEvents.size)
        assertEquals("gemma_install_success", telemetry.loggedEvents[0].first)
    }

    @Test
    fun testFailedError() {
        val telemetry = MockGemmaInstallTelemetry()
        telemetry.setTelemetryEnabled(true)
        telemetry.trackInstallState(BaseModelInstallState.Failed("Disk full"))
        assertEquals(1, telemetry.loggedEvents.size)
        assertEquals("gemma_install_failed", telemetry.loggedEvents[0].first)
        // Rewritten in the P10 follow-up: the installer's own text ("Disk full", a path) no longer leaves the device; one fixed code does.
        assertEquals(mapOf("error" to GEMMA_INSTALL_FAILED_CODE), telemetry.loggedEvents[0].second)
        assertTrue("Disk full" !in telemetry.loggedEvents[0].second.toString())
    }

    @Test
    fun testDisablingTelemetry() {
        val telemetry = MockGemmaInstallTelemetry()
        telemetry.setTelemetryEnabled(false)

        telemetry.trackInstallState(BaseModelInstallState.Downloading(0.25f))
        telemetry.trackInstallState(BaseModelInstallState.Installed("/path"))
        telemetry.trackInstallState(BaseModelInstallState.Failed("Error"))

        assertTrue(telemetry.loggedEvents.isEmpty())
    }

    /**
     * WHY (docs/Plan/17 P5): the install is watched from launch, and may report before the stored choice has been read. Until then the
     * officer may have opted out, so nothing may be sent.
     */
    @Test
    fun nothingIsSentBeforeTheStoredChoiceIsKnown() {
        val telemetry = MockGemmaInstallTelemetry()

        telemetry.trackInstallState(BaseModelInstallState.Downloading(0.5f))
        telemetry.trackInstallState(BaseModelInstallState.Failed("Error"))

        assertTrue(telemetry.loggedEvents.isEmpty())
    }

    @Test
    fun whatHappenedBeforeAnOptOutWasReadIsNeverSent() {
        val telemetry = MockGemmaInstallTelemetry()
        telemetry.trackInstallState(BaseModelInstallState.Failed("Error"))

        telemetry.setTelemetryEnabled(false)
        telemetry.setTelemetryEnabled(true)

        assertTrue(telemetry.loggedEvents.isEmpty(), "opting in later does not cover what happened while opted out")
    }

    /** An officer who allows telemetry is still counted, once: the latest state is kept until the choice is known. */
    @Test
    fun theLatestStateIsSentOnceWhenTheStoredChoiceAllowsIt() {
        val telemetry = MockGemmaInstallTelemetry()
        telemetry.trackInstallState(BaseModelInstallState.Downloading(0.5f))
        telemetry.trackInstallState(BaseModelInstallState.Failed("Error"))

        telemetry.setTelemetryEnabled(true)
        telemetry.setTelemetryEnabled(true)

        assertEquals(listOf("gemma_install_failed"), telemetry.loggedEvents.map { it.first })
    }
}
