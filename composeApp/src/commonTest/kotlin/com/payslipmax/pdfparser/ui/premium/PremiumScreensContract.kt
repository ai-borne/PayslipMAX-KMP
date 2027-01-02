package com.payslipmax.pdfparser.ui.premium

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.runComposeUiTest
import com.payslipmax.pdfparser.billing.PurchaseFailure
import com.payslipmax.pdfparser.billing.PurchaseResult
import com.payslipmax.pdfparser.billing.SubscriptionState
import com.payslipmax.pdfparser.subscription.FeatureGate
import com.payslipmax.pdfparser.testing.FakeBillingManager
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.ui.screens.PayslipUpgradeSheet
import com.payslipmax.pdfparser.ui.screens.PremiumFeaturesScreen
import com.payslipmax.pdfparser.ui.screens.PremiumSettingsCardContentRow
import com.payslipmax.pdfparser.ui.screens.guide.rememberGuideUnlocked
import com.payslipmax.pdfparser.ui.screens.premiumFeatureCatalog
import com.payslipmax.pdfparser.ui.theme.AppStrings
import com.payslipmax.pdfparser.ui.theme.AppStringsPremium
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** WHY (docs/Plan/17 P11): a screen that is already open must follow the store, both ways, without a restart. Run on Android and on Kotlin/Native. */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTestApi::class)
abstract class PremiumScreensContract {
    private val billing = FakeBillingManager(SubscriptionState.Unknown)
    private lateinit var premium: TestPremium

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        premium = TestPremium(FakePayslipDao(), billing)
    }

    @AfterTest
    fun tearDown() {
        premium.close()
        Dispatchers.resetMain()
    }

    private fun ComposeUiTest.shown(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().size

    private fun ComposeUiTest.countAfter(
        state: SubscriptionState,
        text: String,
    ): Int {
        billing.setSubscriptionState(state)
        waitForIdle()
        return shown(text)
    }

    @Test
    fun theOpenPremiumListFollowsAPurchaseAndAnExpiry() =
        runComposeUiTest {
            setContent { premium.Provide { PremiumFeaturesScreen(onNavigateTo = {}, onBack = {}) } }
            val everyRow = premiumFeatureCatalog().size

            assertEquals(everyRow, countAfter(SubscriptionState.Unknown, AppStrings.premiumLockIcon))
            assertEquals(0, countAfter(SubscriptionState.Active(), AppStrings.premiumLockIcon))
            assertEquals(everyRow, countAfter(SubscriptionState.Inactive, AppStrings.premiumLockIcon))
        }

    /** What every other gated screen is built from. S1 and S2: the card said "activated" while the open screens stayed locked. */
    @Test
    fun theSettingsCardTheGuideAndEveryGateChangeTogether() =
        runComposeUiTest {
            setContent { premium.Provide { EveryEntry() } }
            val entries = FeatureGate.values().size + 1

            assertEquals(0, countAfter(SubscriptionState.Inactive, OPEN) + shown(AppStrings.settingsPremiumPlanActive))
            assertEquals(entries to 1, countAfter(SubscriptionState.Active(), OPEN) to shown(AppStrings.settingsPremiumPlanActive))
            assertEquals(0, countAfter(SubscriptionState.Inactive, OPEN) + shown(AppStrings.settingsPremiumPlanActive))
        }

    @Composable
    private fun EveryEntry() =
        Column {
            PremiumSettingsCardContentRow(isPremiumEnabled = rememberHasAccess(FeatureGate.PREMIUM_INTELLIGENCE), onUpgradePrompt = {})
            FeatureGate.values().forEach { if (rememberHasAccess(it)) Text(OPEN) }
            if (rememberGuideUnlocked()) Text(OPEN)
        }

    private fun ComposeUiTest.press(text: String) {
        onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
    }

    /** The sheet keeps nothing: what it shows is the running purchase, so nothing is lost when it goes and comes back (S4). */
    @Test
    fun theSheetShowsARunningRestoreAndThenItsLine() =
        runComposeUiTest {
            billing.fakeFormattedPrice = PRICE
            billing.answer = PurchaseResult.Failed(PurchaseFailure.NOTHING_TO_RESTORE)
            billing.hold()
            setContent { premium.Provide { PayslipUpgradeSheet(onDismiss = {}) } }
            waitForIdle()
            assertEquals(1, shown(PRICE), "the price is read when the sheet opens")

            press(AppStrings.settingsRestorePurchasesTitle)
            onNodeWithText(AppStrings.settingsPremiumUpgradeBtn).assertIsNotEnabled()
            onNodeWithText(AppStrings.btnCancel).assertIsNotEnabled()
            assertEquals(0, shown(AppStringsPremium.nothingToRestore))

            billing.release()
            waitForIdle()
            assertEquals(1, shown(AppStringsPremium.nothingToRestore))
            assertEquals(1, billing.restores)
        }

    @Test
    fun theSheetClosesItselfAfterASuccessAndPutsTheResultAway() =
        runComposeUiTest {
            billing.fakeFormattedPrice = PRICE
            var closed = 0
            val purchases = PurchaseViewModel { billing }
            setContent { premium.Provide { if (closed == 0) PayslipUpgradeSheet(onDismiss = { closed++ }, purchases = purchases) } }
            waitForIdle()

            press(AppStrings.settingsPremiumUpgradeBtn)
            waitUntil(timeoutMillis = 10_000) { closed > 0 }

            assertEquals(1 to PurchaseUiState.Idle, closed to purchases.state.value)
        }

    private companion object {
        const val OPEN = "open"
        const val PRICE = "₹ 199.00"
    }
}
