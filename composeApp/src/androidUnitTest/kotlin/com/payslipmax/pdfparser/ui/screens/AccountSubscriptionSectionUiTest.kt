package com.payslipmax.pdfparser.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import com.payslipmax.pdfparser.crypto.ContextHolder
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.WithTestKoin
import com.payslipmax.pdfparser.testing.preferencesTestModule
import com.payslipmax.pdfparser.ui.PayslipViewModel
import com.payslipmax.pdfparser.ui.platform.FriendOfferStore
import com.payslipmax.pdfparser.ui.screens.friendoffer.FriendOfferSettingsEntry
import com.payslipmax.pdfparser.ui.screens.friendoffer.isFriendOfferEnabled
import com.payslipmax.pdfparser.ui.testPayslipViewModel
import com.payslipmax.pdfparser.ui.theme.AppStrings
import com.payslipmax.pdfparser.ui.theme.AppStringsFriendOffer
import com.payslipmax.pdfparser.ui.theme.AppStringsPremium
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Characterization of the Account & Subscription card: the rows users see today must survive the Friend Offer row being
 * added behind its flag (docs/Plan/16_FriendOffer_PhasePlan.md, P3).
 */
@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AccountSubscriptionSectionUiTest {
    private val testDispatcher = StandardTestDispatcher()
    private lateinit var viewModel: PayslipViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        ContextHolder.context = RuntimeEnvironment.getApplication()
        val dao = FakePayslipDao()
        viewModel = testPayslipViewModel(PayslipRepository(dao, FakePdfParser(), testDispatcher), AppSettingsStore(dao))
        testDispatcher.scheduler.runCurrent()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
        ContextHolder.context = null
    }

    @Composable
    private fun Section(enabled: Boolean? = null) {
        WithTestKoin(preferencesTestModule()) {
            val state = viewModel.uiState.value
            if (enabled == null) {
                AccountSubscriptionSection(viewModel = viewModel, uiState = state, onUpgradePrompt = {}, onNavigateTo = {})
            } else {
                AccountSubscriptionSection(
                    viewModel = viewModel,
                    uiState = state,
                    onUpgradePrompt = {},
                    onNavigateTo = {},
                    friendOfferEntry = {
                        FriendOfferSettingsEntry(enabled = enabled, store = FriendOfferStore.PLAY, onShare = {}, onCopy = {})
                    },
                )
            }
        }
    }

    @Test
    fun todaysRowsArePresent() =
        runComposeUiTest {
            setContent { Section() }
            testDispatcher.scheduler.runCurrent()

            onNodeWithText(AppStrings.settingsRowProfileLabel).assertIsDisplayed()
            onNodeWithText(AppStringsPremium.premiumCatalogTitleDisplay).assertIsDisplayed()
            // Why: the default wiring must follow the kill switch, so the check holds both before (flag false) and after (flag true) P5.
            val expectedRows = if (isFriendOfferEnabled()) 1 else 0
            assertEquals(expectedRows, onAllNodesWithText(AppStringsFriendOffer.rowTitle).fetchSemanticsNodes().size)
        }

    @Test
    fun disabledEntryLeavesEveryExistingRowAndNoFriendOfferRow() =
        runComposeUiTest {
            setContent { Section(enabled = false) }
            testDispatcher.scheduler.runCurrent()

            onNodeWithText(AppStrings.settingsRowProfileLabel).assertIsDisplayed()
            onNodeWithText(AppStringsPremium.premiumCatalogTitleDisplay).assertIsDisplayed()
            assertEquals(0, onAllNodesWithText(AppStringsFriendOffer.rowTitle).fetchSemanticsNodes().size)
        }

    @Test
    fun enabledEntryAddsTheRowAndKeepsEveryExistingRow() =
        runComposeUiTest {
            setContent { Section(enabled = true) }
            testDispatcher.scheduler.runCurrent()

            onNodeWithText(AppStrings.settingsRowProfileLabel).assertIsDisplayed()
            onNodeWithText(AppStringsPremium.premiumCatalogTitleDisplay).assertIsDisplayed()
            onNodeWithText(AppStringsFriendOffer.rowTitle).assertIsDisplayed()
        }
}
