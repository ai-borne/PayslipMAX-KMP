package com.payslipmax.pdfparser.di

import com.payslipmax.pdfparser.billing.BillingManager
import com.payslipmax.pdfparser.billing.PurchaseResult
import com.payslipmax.pdfparser.billing.SubscriptionState
import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.subscription.DevOverride
import com.payslipmax.pdfparser.subscription.FeatureGate
import com.payslipmax.pdfparser.subscription.SubscriptionManager
import com.payslipmax.pdfparser.testing.FakeBillingManager
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.ui.premium.PremiumPriceViewModel
import com.payslipmax.pdfparser.ui.premium.PurchaseJob
import com.payslipmax.pdfparser.ui.premium.PurchaseUiState
import com.payslipmax.pdfparser.ui.premium.PurchaseViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

/** The app's own graph on both platforms. Only the database and the store are made up. */
@OptIn(ExperimentalCoroutinesApi::class)
class PremiumModuleTest {
    private val store = FakeBillingManager(SubscriptionState.Inactive).apply { fakeFormattedPrice = "price" }
    private val leaves =
        module {
            single<PayslipDao> { FakePayslipDao() }
            single<BillingManager> { store }
        }
    private val koin = koinApplication { modules(appKoinModules(platformModules = listOf(leaves))) }.koin

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() {
        koin.close()
        Dispatchers.resetMain()
    }

    /** WHY (plan 17 P11): two owners of access disagree about the override (S3), a second purchase model could pay twice, and the iPhone has a tree per screen. */
    @Test
    fun whoHasPremiumBuyingItAndItsPriceAreEachOnePerProcess() {
        assertSame(koin.get<SubscriptionManager>(), koin.get<SubscriptionManager>())
        assertSame(koin.get<PurchaseViewModel>(), koin.get<PurchaseViewModel>())
        assertSame(koin.get<PremiumPriceViewModel>(), koin.get<PremiumPriceViewModel>())
    }

    /** WHY: one that asked another store than the rest would sell Premium that nobody hears about. */
    @Test
    fun allThreeAskTheStoreThatTheBindingNames() {
        val access = koin.get<SubscriptionManager>().apply { setDevOverride(DevOverride.FOLLOW_FLAG) }

        koin.get<PremiumPriceViewModel>().refresh()
        koin.get<PurchaseViewModel>().buy()

        assertEquals("price", koin.get<PremiumPriceViewModel>().price.value)
        assertEquals(PurchaseUiState.Ended(PurchaseJob.BUY, PurchaseResult.Success), koin.get<PurchaseViewModel>().state.value)
        assertEquals(true, access.hasAccess(FeatureGate.TAX_PLANNER))
    }
}
