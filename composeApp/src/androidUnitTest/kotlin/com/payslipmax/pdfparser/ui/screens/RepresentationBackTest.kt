package com.payslipmax.pdfparser.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.App
import com.payslipmax.pdfparser.Screen
import com.payslipmax.pdfparser.database.RepresentationDraftEntity
import com.payslipmax.pdfparser.nav.AppNavState
import com.payslipmax.pdfparser.onboarding.OnboardingManager
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.testing.FakeOnboardingStorage
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.modelDownloadTestModule
import com.payslipmax.pdfparser.testing.preferencesTestModule
import com.payslipmax.pdfparser.ui.FakeFinancialIntelligenceRepository
import com.payslipmax.pdfparser.ui.PayslipViewModel
import com.payslipmax.pdfparser.ui.corrections.correctionsTestModule
import com.payslipmax.pdfparser.ui.history.historyTestModule
import com.payslipmax.pdfparser.ui.premium.premiumTestModule
import com.payslipmax.pdfparser.ui.representation.RepresentationViewModel
import com.payslipmax.pdfparser.ui.settings.testPreferences
import com.payslipmax.pdfparser.ui.testPayslipViewModel
import com.payslipmax.pdfparser.ui.theme.AppStrings
import com.payslipmax.pdfparser.ui.theme.AppStringsPremium
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.Rule
import org.junit.runner.RunWith
import org.koin.core.context.loadKoinModules
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * System Back on the letters screen inside the real app shell (docs/Plan/17 P4): Back with a letter open is the same as Cancel, and only
 * the next Back leaves the screen. Two handlers share that gesture (the screen's and App's), so it is tested with both in place.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RepresentationBackTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val main = StandardTestDispatcher()
    private val dao = FakePayslipDao()
    private val letter = RepresentationDraftEntity("letter", "01/2031", "TPTA_ENTITLEMENT", "PCDA_O_PUNE", "A made-up subject", "Old text", 1L)
    private lateinit var viewModel: PayslipViewModel
    private lateinit var representationViewModel: RepresentationViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(main)
        runBlocking { dao.insertRepresentationDraft(letter) }
        viewModel = testPayslipViewModel(PayslipRepository(dao, FakePdfParser(), Dispatchers.Unconfined), AppSettingsStore(dao))
        representationViewModel = RepresentationViewModel(FakeFinancialIntelligenceRepository(dao), MutableStateFlow(0))
        // Neither test hands the screen its letters: it asks Koin, as in the app. PayslipApplication has started Koin by now.
        loadKoinModules(
            listOf(module { single { representationViewModel } }, preferencesTestModule { testPreferences(dao) }, modelDownloadTestModule(), correctionsTestModule { viewModel }, historyTestModule { viewModel }, premiumTestModule()),
        )
    }

    @AfterTest
    fun tearDown() {
        viewModel.viewModelScope.cancel()
        representationViewModel.viewModelScope.cancel()
        main.scheduler.runCurrent()
        Dispatchers.resetMain()
        stopKoin()
    }

    private fun settle() {
        main.scheduler.runCurrent()
        composeRule.waitForIdle()
    }

    private fun pressBack() {
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    private fun editLetter() {
        composeRule.onNodeWithText(AppStringsPremium.representationEditBtn).performClick()
        settle()
        composeRule.onNode(hasSetTextAction()).performTextReplacement("Thrown away")
        settle()
    }

    private fun savedLetters() = runBlocking { dao.getAllRepresentationDrafts().first() }

    @Test
    fun backClosesAnOpenLetterFirstAndOnlyThenTheScreen() {
        val onboarding = OnboardingManager(FakeOnboardingStorage(hasCompletedOnboarding = true, hasSeenUploadCoachmark = true))
        val navState = AppNavState().apply { push(Screen.Representation) }
        composeRule.setContent {
            App(viewModel = viewModel, onPickPdf = {}, onOpenPdf = { _, _ -> }, navState = navState, onboardingManager = onboarding)
        }
        settle() // reads the lock setting; the screen is drawn only then
        settle() // reads its letters
        editLetter()

        pressBack()
        assertEquals(Screen.Representation, navState.activeDetail)
        composeRule.onNodeWithText(letter.subject).assertIsDisplayed()
        composeRule.onNode(hasSetTextAction()).assertDoesNotExist()
        assertEquals(listOf(letter), savedLetters(), "Back keeps the old text, like Cancel")

        pressBack()
        assertEquals(null, navState.activeDetail)
        composeRule.onNodeWithText(AppStrings.navigationHome).assertIsDisplayed()
        assertFalse(composeRule.activity.isFinishing)
    }

    @Test
    fun backFromAnOpenLetterStopsBlockingTheSwipe() {
        val guardReports = mutableListOf<Boolean>()
        composeRule.setContent { RepresentationScreen(onBack = {}, onUnsavedStateChanged = { guardReports += it }) }
        settle() // reads the lock setting; the screen is drawn only then
        settle() // reads its letters
        editLetter()
        assertEquals(listOf(false, true), guardReports)

        pressBack()

        assertEquals(listOf(false, true, false), guardReports)
    }
}
