package com.payslipmax.pdfparser

import androidx.compose.ui.test.onNodeWithText
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.insights.gemma.BaseModelInstallState
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What a recreated activity does to the download, and what is reported about it, in the real `App` (docs/Plan/17 P6). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppModelDownloadReportsTest : AppModelDownloadHarness() {
    /** WHY: this is the retry a failed or paused download gets without a tap. Lost, it would stay broken until the process ends. */
    @Test
    fun aRecreatedActivityAsksForAMissingModelAgain() {
        launchApp()
        report(BaseModelInstallState.Failed(RAW_ERROR))

        openActivity()

        assertEquals(2, installer.installs)
        assertTrue(bannerIsShown(), "the failure is still there to retry")
    }

    /** Today's behaviour: the dismiss is forgotten with the old view model. */
    @Test
    fun aDismissedBannerAfterTheActivityIsRecreated() {
        launchApp()
        report(BaseModelInstallState.Failed(RAW_ERROR))
        tapDismiss()

        openActivity()

        assertTrue(bannerIsShown())
    }

    /** Today's behaviour: the old view model keeps listening, so each one reports the same install. */
    @Test
    fun whatIsReportedAfterTheActivityIsRecreated() {
        launchApp()
        openActivity()

        report(BaseModelInstallState.Installed("/model"))
        assertEquals(listOf("gemma_install_success", "gemma_install_success"), sentEvents())

        openActivity()
        assertEquals(3, sentEvents().size, "and once more for an install that is long over")
    }

    // --- Telemetry and logs ---

    @Test
    fun nothingIsSentAfterAnOptOut() {
        launchApp(AppSettingsEntity(isTelemetryEnabled = false))

        report(BaseModelInstallState.Downloading(0.5f))
        report(BaseModelInstallState.Failed(RAW_ERROR))
        openActivity()

        assertEquals(emptyList(), sentEvents())
    }

    @Test
    fun nothingIsSentBeforeTheStoredOptOutHasBeenRead() {
        store(AppSettingsEntity(isTelemetryEnabled = false))
        openActivity()
        report(BaseModelInstallState.Failed(RAW_ERROR))
        assertEquals(1, installer.installs, "premise: the download does not wait for the settings")
        assertEquals(emptyList(), sentEvents(), "not read yet is not a yes")

        readDatabase()
        settle()
        assertFalse(telemetry.isTelemetryEnabledState, "premise: the opt-out has been read now")
        assertEquals(emptyList(), sentEvents())
    }

    /** WHY: the store's own error text can hold a path or an address. The officer sees a fixed sentence, and nothing else gets the text. */
    @Test
    fun theRawErrorTextReachesNeitherScreenNorTelemetryNorLog() {
        launchApp()

        report(BaseModelInstallState.Failed(RAW_ERROR))

        assertEquals(listOf("gemma_install_failed"), sentEvents())
        assertFalse(RAW_ERROR in telemetry.loggedEvents.toString())
        composeRule.onNodeWithText(RAW_ERROR, substring = true).assertDoesNotExist()
        assertTrue(ShadowLog.getLogs().none { RAW_ERROR in it.msg.orEmpty() || RAW_ERROR in it.throwable?.message.orEmpty() })
    }
}
