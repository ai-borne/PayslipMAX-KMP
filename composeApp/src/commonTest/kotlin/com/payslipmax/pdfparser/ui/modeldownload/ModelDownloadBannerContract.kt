package com.payslipmax.pdfparser.ui.modeldownload

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.insights.gemma.BaseModelInstallState
import com.payslipmax.pdfparser.testing.FakeGemmaBaseModelInstaller
import com.payslipmax.pdfparser.ui.screens.BaseModelDownloadBanner
import com.payslipmax.pdfparser.ui.theme.GemmaModelStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.koin.compose.KoinIsolatedContext
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The start of the download and its banner over the real model, as both apps place them (docs/Plan/17 P6): each asks Koin by itself, so the
 * two must meet in one model. Run on Android by `ModelDownloadBannerTest` and on Kotlin/Native by `ModelDownloadBannerIosTest`; the whole
 * `App` around them is tested on Android (`AppModelDownloadTest`).
 */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTestApi::class)
abstract class ModelDownloadBannerContract {
    private val main = StandardTestDispatcher()
    private val installer = FakeGemmaBaseModelInstaller()
    private val model by lazy { testModelDownload(installer) }

    @BeforeTest
    fun setUpMain() = Dispatchers.setMain(main)

    @AfterTest
    fun tearDownMain() {
        model.viewModelScope.cancel()
        main.scheduler.runCurrent()
        Dispatchers.resetMain()
    }

    /** Draws, runs what drawing or a tap started, and draws the result. */
    private fun ComposeUiTest.settle() {
        waitForIdle()
        main.scheduler.runCurrent()
        waitForIdle()
    }

    private fun ComposeUiTest.openApp() {
        val koin = koinApplication { modules(module { single { model } }) }
        setContent {
            KoinIsolatedContext(koin) {
                MaterialTheme {
                    Column {
                        StartModelDownload()
                        BaseModelDownloadBanner()
                    }
                }
            }
        }
        settle()
    }

    private fun ComposeUiTest.report(state: BaseModelInstallState) {
        installer.emit(state)
        settle()
    }

    @Test
    fun openingTheAppAsksForTheModelOnce() =
        runComposeUiTest {
            openApp()
            report(BaseModelInstallState.Downloading(0.3f))

            assertEquals(1, installer.installs, "drawing the banner again must not ask again")
            onNodeWithText("${GemmaModelStrings.gemmaModelDownloadingTitle} (30%)").assertExists()
        }

    @Test
    fun resumeAsksTheStoreAndDismissHidesTheBanner() =
        runComposeUiTest {
            openApp()
            report(BaseModelInstallState.NeedsUserConfirmation)

            onNodeWithText(GemmaModelStrings.gemmaModelDownloadCellularAction).performClick()
            settle()
            assertEquals(2, installer.installs)

            onNodeWithContentDescription(GemmaModelStrings.gemmaModelDismissAction).performClick()
            settle()
            onNodeWithText(GemmaModelStrings.gemmaModelWaitingForWifiTitle).assertDoesNotExist()
            assertEquals(2, installer.installs)
        }
}
