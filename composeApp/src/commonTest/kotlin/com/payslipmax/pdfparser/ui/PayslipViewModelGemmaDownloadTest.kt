package com.payslipmax.pdfparser.ui

import com.payslipmax.pdfparser.insights.gemma.BaseModelInstallState
import com.payslipmax.pdfparser.insights.gemma.GemmaModelFileOps
import com.payslipmax.pdfparser.insights.gemma.GemmaModelStorageManager
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.testing.FakeGemmaBaseModelInstaller
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
 * TDD tests for Gemma Base Model background install lifecycle in [PayslipViewModel].
 * Verifies that NeedsUserConfirmation / WaitingForWifi states are mapped to [isWaitingForWifi]
 * rather than confusing users with false fatal download errors.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PayslipViewModelGemmaDownloadTest {
    private val testDispatcher = UnconfinedTestDispatcher()
    private var fakeInstaller = FakeGemmaBaseModelInstaller()
    private lateinit var viewModel: PayslipViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        val dao = FakePayslipDao()
        val repository = PayslipRepository(dao, FakePdfParser(), Dispatchers.Unconfined)
        viewModel =
            PayslipViewModel(
                repository = repository,
                settingsStore = AppSettingsStore(dao),
                gemmaBaseModelInstaller = fakeInstaller,
            )
    }

    @AfterTest
    fun tearDown() {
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
            fakeInstaller = FakeGemmaBaseModelInstaller()
            val ready =
                GemmaModelStorageManager(
                    storageDir = { "/models" },
                    fileOps =
                        object : GemmaModelFileOps {
                            override fun exists(path: String) = true
                        },
                    isDeviceSupported = { true },
                )
            val dao = FakePayslipDao()
            PayslipViewModel(PayslipRepository(dao, FakePdfParser(), Dispatchers.Unconfined), AppSettingsStore(dao), null, fakeInstaller, ready)
            advanceUntilIdle()

            assertEquals(0, fakeInstaller.installs)
        }
}
