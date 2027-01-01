package com.payslipmax.pdfparser

import androidx.compose.ui.test.onNodeWithText
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.insights.gemma.BaseModelInstallState
import com.payslipmax.pdfparser.logging.Logger
import com.payslipmax.pdfparser.telemetry.CrashReporter
import com.payslipmax.pdfparser.testing.FakeCrashReporter
import org.junit.runner.RunWith
import org.koin.core.context.loadKoinModules
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import java.io.ByteArrayOutputStream
import java.io.PrintStream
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

        recreateActivity()

        assertEquals(2, installer.installs)
        assertTrue(bannerIsShown(), "the failure is still there to retry")
    }

    /** The owner's choice (2027-01-01): a dark-mode switch does not undo a tap. Before P6 it did. */
    @Test
    fun aDismissedBannerAfterTheActivityIsRecreated() {
        launchApp()
        report(BaseModelInstallState.Failed(RAW_ERROR))
        tapDismiss()

        recreateActivity()

        assertFalse(bannerIsShown())
        assertEquals(2, installer.installs, "the retry still runs")
    }

    /** WHY: before P6 the old view model kept listening, so each recreated activity counted the same install once more. */
    @Test
    fun whatIsReportedAfterTheActivityIsRecreated() {
        launchApp()
        recreateActivity()

        report(BaseModelInstallState.Installed("/model"))
        recreateActivity()

        assertEquals(listOf("gemma_install_success"), sentEvents())
    }

    // --- Telemetry and logs ---

    @Test
    fun nothingIsSentAfterAnOptOut() {
        launchApp(AppSettingsEntity(isTelemetryEnabled = false))

        report(BaseModelInstallState.Downloading(0.5f))
        report(BaseModelInstallState.Failed(RAW_ERROR))
        recreateActivity()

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
        // `Logger` writes to standard output and to the crash reporter of the Koin that PayslipApplication started.
        val crashReporter = FakeCrashReporter()
        loadKoinModules(module { single<CrashReporter> { crashReporter } })
        val printed = ByteArrayOutputStream()
        val console = System.out
        System.setOut(PrintStream(printed))
        try {
            launchApp()
            report(BaseModelInstallState.Failed(RAW_ERROR))
            Logger.w("premise", "this line is seen")
        } finally {
            System.setOut(console)
            stopKoin()
        }

        assertEquals(listOf("gemma_install_failed"), sentEvents())
        composeRule.onNodeWithText(RAW_ERROR, substring = true).assertDoesNotExist()
        val logged = printed.toString() + crashReporter.logs + ShadowLog.getLogs().map { "${it.msg} ${it.throwable?.message}" }
        assertEquals(2, Regex("this line is seen").findAll(logged).count(), "premise: the console and the crash reporter are both watched")
        assertFalse(RAW_ERROR in logged + telemetry.loggedEvents)
    }
}
