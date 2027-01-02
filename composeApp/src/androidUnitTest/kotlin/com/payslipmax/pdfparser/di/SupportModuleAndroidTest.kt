package com.payslipmax.pdfparser.di

import com.payslipmax.pdfparser.billing.BillingManager
import com.payslipmax.pdfparser.billing.PurchaseFailure
import com.payslipmax.pdfparser.billing.PurchaseResult
import com.payslipmax.pdfparser.billing.SubscriptionState
import com.payslipmax.pdfparser.crypto.ContextHolder
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.subscription.DevOverride
import com.payslipmax.pdfparser.subscription.FeatureGate
import com.payslipmax.pdfparser.subscription.SubscriptionManager
import com.payslipmax.pdfparser.telemetry.InstallationIdManager
import com.payslipmax.pdfparser.testing.FakeBillingManager
import com.payslipmax.pdfparser.testing.FakeInstallationIdStorage
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.ui.premium.PremiumPriceViewModel
import com.payslipmax.pdfparser.ui.premium.PurchaseJob
import com.payslipmax.pdfparser.ui.premium.PurchaseUiState
import com.payslipmax.pdfparser.ui.premium.PurchaseViewModel
import com.payslipmax.pdfparser.ui.support.EmailSender
import com.payslipmax.pdfparser.ui.support.IssueReporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.runner.RunWith
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBuild
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * On Android, `provideBillingManager()` answers with a stand-in until the app context is set. A support report or a purchase that
 * kept it would have no purchase ID, and no real store behind it, until the app restarts (docs/Plan/17 P3 and P11).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SupportModuleAndroidTest {
    private val purchaseId = "\$RCAnonymousID:0123456789abcdef0123456789abcdef"
    private val bodies = mutableListOf<String>()
    private val storage = FakeInstallationIdStorage()
    private val koin =
        koinApplication {
            modules(
                billingModule(),
                supportModule(),
                premiumModule(),
                module {
                    single { InstallationIdManager(storage) }
                    single { AppSettingsStore(FakePayslipDao()) }
                    single<EmailSender> { EmailSender { _, _, body -> bodies += body } }
                },
            )
        }.koin

    // The slot where provideBillingManager() keeps the real manager. Filled by reflection, because the real one needs the store's SDK.
    private val realManagerSlot =
        Class.forName("com.payslipmax.pdfparser.billing.BillingProvider_androidKt").getDeclaredField("cachedBillingManager").apply { isAccessible = true }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() {
        koin.close()
        Dispatchers.resetMain()
        realManagerSlot.set(null, null)
        ContextHolder.context = null
    }

    @Test
    fun aStandInHandedOutBeforeTheAppContextExistsIsNotKept() {
        val real = aPhoneWhoseStoreIs(FakeBillingManager().apply { fakeAnonymousAppUserId = purchaseId })

        ContextHolder.context = null
        assertNotSame<BillingManager>(real, koin.get<BillingManager>(), "premise: no context, so a stand-in")
        koin.get<IssueReporter>().submitIssueReport("early")

        ContextHolder.context = RuntimeEnvironment.getApplication()
        assertSame<BillingManager>(real, koin.get<BillingManager>())
        assertSame(koin.get<BillingManager>(), koin.get<BillingManager>(), "purchases and the report get the one real manager")
        koin.get<IssueReporter>().submitIssueReport("later")

        assertEquals(listOf(false, true), bodies.map { it.contains("Purchase ID: $purchaseId") })
    }

    private fun aPhoneWhoseStoreIs(real: FakeBillingManager): FakeBillingManager {
        realManagerSlot.set(null, real)
        // Past this line provideBillingManager() no longer sees a test device, so it takes the same branches as on a phone.
        ShadowBuild.setFingerprint("phone")
        ShadowBuild.setHardware("phone")
        return real
    }

    /** These three live as long as the app, so unlike a `factory` they get no second chance: each must ask again by itself. */
    @Test
    fun accessBuyingAndThePriceLeaveTheStandInAsSoonAsThereIsAStore() {
        val real = aPhoneWhoseStoreIs(FakeBillingManager(SubscriptionState.Inactive).apply { fakeFormattedPrice = "₹ 199.00" })
        ContextHolder.context = null
        val access = koin.get<SubscriptionManager>().apply { setDevOverride(DevOverride.FOLLOW_FLAG) }
        val purchases = koin.get<PurchaseViewModel>().apply { buy() }
        val prices = koin.get<PremiumPriceViewModel>().apply { refresh() }
        assertEquals(PurchaseUiState.Ended(PurchaseJob.BUY, PurchaseResult.Failed(PurchaseFailure.NOT_FOR_SALE)), purchases.state.value, "premise: a stand-in")
        assertFalse(access.hasAccess(FeatureGate.TAX_PLANNER))

        ContextHolder.context = RuntimeEnvironment.getApplication()
        prices.refresh()
        purchases.buy()

        assertEquals("₹ 199.00", prices.price.value)
        assertEquals(PurchaseUiState.Ended(PurchaseJob.BUY, PurchaseResult.Success) to 1, purchases.state.value to real.purchases)
        assertTrue(access.hasAccess(FeatureGate.TAX_PLANNER), "the same owner of access must hear the real store")
    }

    // Why: built when Settings opens, sent later. Nothing may be read, or an ID created, before the user presses Send.
    @Test
    fun buildingTheReporterDoesNotReadTheInstallationId() {
        val reporter = koin.get<IssueReporter>()
        assertEquals(null, storage.getInstallationId())
        storage.saveInstallationId("PMX-LATER1")

        reporter.submitIssueReport("x")

        assertTrue(bodies.single().contains("Installation ID: PMX-LATER1"))
    }
}
