package com.payslipmax.pdfparser.ui.premium

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.runComposeUiTest
import com.payslipmax.pdfparser.billing.FakeBillingManager
import com.payslipmax.pdfparser.billing.SubscriptionState
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.ui.screens.PremiumFeaturesScreen
import com.payslipmax.pdfparser.ui.screens.premiumFeatureCatalog
import com.payslipmax.pdfparser.ui.theme.AppStrings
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

    private fun ComposeUiTest.lockedRowsAfter(state: SubscriptionState): Int {
        billing.setSubscriptionState(state)
        waitForIdle()
        return onAllNodesWithText(AppStrings.premiumLockIcon).fetchSemanticsNodes().size
    }

    @Test
    fun theOpenPremiumListFollowsAPurchaseAndAnExpiry() =
        runComposeUiTest {
            setContent { PremiumFeaturesScreen(premium.viewModel, onNavigateTo = {}, onBack = {}) }
            val everyRow = premiumFeatureCatalog().size

            assertEquals(everyRow, lockedRowsAfter(SubscriptionState.Unknown))
            assertEquals(0, lockedRowsAfter(SubscriptionState.Active()))
            assertEquals(everyRow, lockedRowsAfter(SubscriptionState.Inactive))
        }
}
