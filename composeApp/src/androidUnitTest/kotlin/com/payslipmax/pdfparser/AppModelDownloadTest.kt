package com.payslipmax.pdfparser

import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.domain.AppIntegrityStatus
import com.payslipmax.pdfparser.domain.FakeAppIntegrityChecker
import com.payslipmax.pdfparser.insights.gemma.BaseModelInstallState
import com.payslipmax.pdfparser.ui.PayslipViewModel
import com.payslipmax.pdfparser.ui.theme.GemmaModelStrings
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Starting the download at launch, and the banner that follows it, in the real `App` (docs/Plan/17 P6). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppModelDownloadTest : AppModelDownloadHarness() {
    /** WHY: started by the banner, the download would wait for the PIN, and an officer who only glances at the lock screen never gets the model. */
    @Test
    fun theDownloadStartsBehindTheLockScreen() {
        val viewModel = launchApp(AppSettingsEntity(isLockEnabled = true, appPinHash = "hash"))
        report(BaseModelInstallState.NeedsUserConfirmation)

        assertTrue(viewModel.uiState.value.isAppLocked, "premise: the app is waiting for the PIN")
        assertEquals(1, installer.installs)
        assertFalse(bannerIsShown(), "the lock screen shows nothing of the app")
    }

    @Test
    fun theDownloadStartsEvenWhenTheIntegrityCheckBlocksTheApp() {
        openActivity {
            PayslipViewModel(
                repository = koin.koin.get(),
                settingsStore = koin.koin.get(),
                gemmaBaseModelInstaller = installer,
                gemmaInstallTelemetry = telemetry,
                appIntegrityChecker = FakeAppIntegrityChecker(AppIntegrityStatus.Sideloaded("test")),
            )
        }

        assertEquals(1, installer.installs)
    }

    // --- The banner ---

    @Test
    fun theBannerFollowsTheDownload() {
        launchApp()
        assertFalse(bannerIsShown(), "nothing to say before the store answers")

        report(BaseModelInstallState.Downloading(0.65f))
        assertShown("${GemmaModelStrings.gemmaModelDownloadingTitle} (65%)")
        assertShown(GemmaModelStrings.gemmaModelDownloadBannerMessage)

        report(BaseModelInstallState.NeedsUserConfirmation)
        assertShown(GemmaModelStrings.gemmaModelWaitingForWifiTitle)
        assertShown(GemmaModelStrings.gemmaModelWaitingForWifiSubtitle)
        assertShown(GemmaModelStrings.gemmaModelDownloadCellularAction)

        report(BaseModelInstallState.Failed(RAW_ERROR))
        assertShown(GemmaModelStrings.gemmaModelPausedTitle)
        assertShown(GemmaModelStrings.gemmaModelPausedSubtitle)
        assertShown(GemmaModelStrings.gemmaModelRetryAction)

        report(BaseModelInstallState.Installed("/model"))
        assertFalse(bannerIsShown())
    }

    /** WHY: every build that does not come from Google Play fails with -15. There is nothing the officer can do about it. */
    @Test
    fun errorMinusFifteenShowsNoBanner() {
        launchApp()

        report(BaseModelInstallState.Failed("Local AI model requires Google Play installation (Error -15: Unrecognized install)"))

        assertFalse(bannerIsShown())
    }

    /** The owner kept this rule on 2027-01-01: a failure after a dismiss stays hidden too. */
    @Test
    fun dismissHidesTheBannerWhileTheDownloadGoesOn() {
        launchApp()
        report(BaseModelInstallState.Downloading(0.1f))
        val asked = installer.installs

        tapDismiss()
        assertFalse(bannerIsShown())

        report(BaseModelInstallState.Downloading(0.8f))
        report(BaseModelInstallState.Failed(RAW_ERROR))
        assertFalse(bannerIsShown())
        assertEquals(asked, installer.installs, "dismiss neither stops nor restarts the download")
        assertEquals("75%", telemetry.loggedEvents[1].second?.get("progress"), "the app still follows the download")
    }

    @Test
    fun resumeAndRetryAskTheStoreAgain() {
        launchApp()
        for ((state, button) in listOf(
            BaseModelInstallState.NeedsUserConfirmation to GemmaModelStrings.gemmaModelDownloadCellularAction,
            BaseModelInstallState.Failed(RAW_ERROR) to GemmaModelStrings.gemmaModelRetryAction,
        )) {
            report(state)
            val before = installer.installs
            composeRule.onNodeWithText(button).performClick()
            settle()
            assertEquals(before + 1, installer.installs, button)
        }
        report(BaseModelInstallState.Downloading(0.2f))
        assertShown("${GemmaModelStrings.gemmaModelDownloadingTitle} (20%)")
    }
}
