package com.payslipmax.pdfparser.ui.modeldownload

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.insights.gemma.BaseModelInstallState
import com.payslipmax.pdfparser.testing.FakeGemmaBaseModelInstaller
import com.payslipmax.pdfparser.testing.FakeGemmaInstallTelemetry
import com.payslipmax.pdfparser.testing.MockGemmaInstallTelemetry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The life of the AI model download in [ModelDownloadViewModel] (docs/Plan/17 P6). NeedsUserConfirmation and waiting for Wi-Fi map to
 * [ModelDownloadUiState.isWaitingForWifi], so nobody is told that a paused download has failed. Moved from
 * `PayslipViewModelGemmaDownloadTest` and, where a test says so, from two others.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ModelDownloadViewModelTest {
    private val fakeInstaller = FakeGemmaBaseModelInstaller()
    private lateinit var viewModel: ModelDownloadViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = testModelDownload(fakeInstaller)
    }

    @AfterTest
    fun tearDown() {
        viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun needsUserConfirmationSetsWaitingForWifiState() =
        runTest {
            fakeInstaller.emit(BaseModelInstallState.NeedsUserConfirmation)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertTrue(state.isWaitingForWifi, "NeedsUserConfirmation should set isWaitingForWifi = true")
            assertFalse(state.isDownloadingModel, "NeedsUserConfirmation should not report active downloading")
            assertNull(state.modelDownloadError, "Waiting for Wi-Fi / confirmation is not an error")
        }

    @Test
    fun downloadingStateClearsWaitingForWifiAndSetsProgress() =
        runTest {
            fakeInstaller.emit(BaseModelInstallState.NeedsUserConfirmation)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.isWaitingForWifi)

            fakeInstaller.emit(BaseModelInstallState.Downloading(0.45f))
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isWaitingForWifi, "Downloading should clear isWaitingForWifi")
            assertTrue(state.isDownloadingModel, "Downloading should set isDownloadingModel = true")
            assertEquals(0.45f, state.modelDownloadProgress)
            assertNull(state.modelDownloadError)
        }

    @Test
    fun installedStateClearsAllDownloadingFlags() =
        runTest {
            fakeInstaller.emit(BaseModelInstallState.Installed("/path/to/model.bin"))
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isWaitingForWifi)
            assertFalse(state.isDownloadingModel)
            assertEquals(1f, state.modelDownloadProgress)
            assertNull(state.modelDownloadError)
        }

    @Test
    fun failedStateSetsErrorAndClearsWaitingAndDownloading() =
        runTest {
            fakeInstaller.emit(BaseModelInstallState.Failed("Disk full"))
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isWaitingForWifi)
            assertFalse(state.isDownloadingModel)
            assertEquals("Disk full", state.modelDownloadError)
        }

    @Test
    fun resumeModelDownloadTriggersInstallerInstall() =
        runTest {
            val before = fakeInstaller.installs
            viewModel.resumeModelDownload()
            advanceUntilIdle()

            assertEquals(before + 1, fakeInstaller.installs, "resumeModelDownload must invoke installer.install()")
        }

    @Test
    fun dismissModelBannerSetsDismissedFlag() =
        runTest {
            assertFalse(viewModel.uiState.value.isModelBannerDismissed)

            viewModel.dismissModelBanner()
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.isModelBannerDismissed)
        }

    @Test
    fun resumeModelDownloadResetsDismissedFlag() =
        runTest {
            viewModel.dismissModelBanner()
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.isModelBannerDismissed)

            val before = fakeInstaller.installs
            viewModel.resumeModelDownload()
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.isModelBannerDismissed)
            assertEquals(before + 1, fakeInstaller.installs)
        }

    @Test
    fun simulateGemmaDownloadFailureUpdatesState() =
        runTest {
            viewModel.dismissModelBanner()
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.isModelBannerDismissed)

            viewModel.simulateGemmaDownloadFailure("Network error")
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("Network error", state.modelDownloadError)
            assertFalse(state.isDownloadingModel)
            assertFalse(state.isWaitingForWifi)
            assertFalse(state.isModelBannerDismissed)
        }

    @Test
    fun simulateGemmaWaitingForWifiUpdatesState() =
        runTest {
            viewModel.dismissModelBanner()
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.isModelBannerDismissed)

            viewModel.simulateGemmaWaitingForWifi()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertTrue(state.isWaitingForWifi)
            assertFalse(state.isDownloadingModel)
            assertNull(state.modelDownloadError)
            assertFalse(state.isModelBannerDismissed)
        }

    /** WHY: asked for again on every launch, the store would fetch or re-check a 557 MB file for nothing. */
    @Test
    fun aModelThatIsAlreadyOnThePhoneIsNotAskedForAgain() =
        runTest {
            val installer = FakeGemmaBaseModelInstaller()

            testModelDownload(installer, modelIsOnThePhone = true).ensureModelInstalled()

            assertEquals(0, installer.installs)
        }

    /** Moved from PayslipViewModelStartupTest, whose view model no longer starts the download. */
    @Test
    fun aMissingModelIsAskedForOnceAndTheDownloadIsFollowed() =
        runTest {
            fakeInstaller.emit(BaseModelInstallState.NeedsUserConfirmation)

            viewModel.ensureModelInstalled()

            assertEquals(1, fakeInstaller.installs, "a missing model must be asked for once")
            assertTrue(viewModel.uiState.value.isWaitingForWifi, "the model download must be followed")
        }

    /** WHY: whoever builds the model first must not start the download by it, or it could start before the store can ask its question. */
    @Test
    fun buildingItAsksForNothing() =
        runTest {
            assertEquals(0, fakeInstaller.installs)
        }

    /** Moved from GemmaInstallTelemetryIntegrationTest with its name. */
    @Test
    fun testInstallStatePropagationToTelemetry() =
        runTest {
            val fakeTelemetry = FakeGemmaInstallTelemetry()
            testModelDownload(fakeInstaller, fakeTelemetry)

            fakeInstaller.emit(BaseModelInstallState.Downloading(0.25f))

            assertEquals(listOf(BaseModelInstallState.NotStarted, BaseModelInstallState.Downloading(0.25f)), fakeTelemetry.trackedStates)
        }

    /** WHY: every recreated activity opens the app again. Before P6 each one added a listener, and one install was counted several times. */
    @Test
    fun openingTheAppAgainRetriesButReportsEachStateOnce() =
        runTest {
            val telemetry = MockGemmaInstallTelemetry().apply { setTelemetryEnabled(true) }
            val installer = FakeGemmaBaseModelInstaller()
            val model = testModelDownload(installer, telemetry)
            model.ensureModelInstalled()
            model.ensureModelInstalled()
            assertEquals(2, installer.installs, "a model still missing is asked for again")

            installer.emit(BaseModelInstallState.Failed("made up"))
            model.ensureModelInstalled()
            installer.emit(BaseModelInstallState.Installed("/model"))

            assertEquals(listOf("gemma_install_failed", "gemma_install_success"), telemetry.loggedEvents.map { it.first })
        }

    /** The owner's choice (2027-01-01): only Resume or a fresh start of the app brings a dismissed banner back. */
    @Test
    fun openingTheAppAgainOrALaterFailureLeavesTheBannerDismissed() =
        runTest {
            viewModel.dismissModelBanner()

            viewModel.ensureModelInstalled()
            fakeInstaller.emit(BaseModelInstallState.Failed("made up"))

            assertTrue(viewModel.uiState.value.isModelBannerDismissed)
        }
}
