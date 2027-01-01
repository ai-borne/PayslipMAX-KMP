package com.payslipmax.pdfparser.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.ui.PayslipViewModel
import com.payslipmax.pdfparser.ui.modeldownload.testModelDownload
import com.payslipmax.pdfparser.ui.testPayslipViewModel
import com.payslipmax.pdfparser.ui.theme.AppStringsSupport
import com.payslipmax.pdfparser.ui.theme.GemmaModelStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

/**
 * The sandbox's two "simulate" rows, next to the banner they must change (docs/Plan/17 P6). They are the only way to see these banners on a
 * build that does not come from Google Play. Debug only: the release build has no sandbox.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SandboxModelDownloadUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var viewModel: PayslipViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val dao = FakePayslipDao()
        viewModel = testPayslipViewModel(PayslipRepository(dao, FakePdfParser(), Dispatchers.Unconfined), AppSettingsStore(dao))
    }

    @AfterTest
    fun tearDown() {
        viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun eachSimulateRowShowsItsOwnBanner() {
        val model = testModelDownload()
        composeRule.setContent {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                BaseModelDownloadBanner(model)
                DeveloperSandboxSection(devModeEnabled = true, viewModel = viewModel, modelDownload = model)
            }
        }

        composeRule.onNodeWithText(AppStringsSupport.settingsStagingSimulateAiFailureBtn).performScrollTo().performClick()
        composeRule.onNodeWithText(GemmaModelStrings.gemmaModelPausedTitle).assertExists()

        composeRule.onNodeWithText(AppStringsSupport.settingsStagingSimulateAiWaitingForWifiBtn).performScrollTo().performClick()
        composeRule.onNodeWithText(GemmaModelStrings.gemmaModelWaitingForWifiTitle).assertExists()
        model.viewModelScope.cancel()
    }
}
