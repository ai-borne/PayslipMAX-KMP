package com.payslipmax.pdfparser.ui.premium

import androidx.compose.runtime.Composable
import com.payslipmax.pdfparser.billing.BillingManager
import com.payslipmax.pdfparser.billing.NoStoreBillingManager
import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.subscription.FeatureGate
import com.payslipmax.pdfparser.subscription.SubscriptionManager
import com.payslipmax.pdfparser.subscription.isDebugBuild
import com.payslipmax.pdfparser.testing.testSubscriptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.koin.compose.KoinIsolatedContext
import org.koin.core.module.Module
import org.koin.dsl.koinApplication
import org.koin.dsl.module

/**
 * Premium over a test's own database and store, as a store build decides it. The one place in these tests that knows which class answers, so they
 * stay the same when it changes (docs/Plan/17 P11).
 */
class TestPremium(
    dao: PayslipDao,
    billing: BillingManager,
    settingsStore: AppSettingsStore = AppSettingsStore(dao),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    val subscriptions = testSubscriptions(dao, billing, settingsStore, scope)
    private val koin = koinApplication { modules(premiumTestModule(billing) { subscriptions }) }

    /** The one answer that every gate gives now; the gates never differ. */
    val isOpen: Boolean get() = FeatureGate.values().map { subscriptions.hasAccess(it) }.distinct().single()

    @Composable
    fun Provide(screen: @Composable () -> Unit) = KoinIsolatedContext(koin, screen)

    fun close() {
        scope.cancel()
        koin.close()
    }
}

/**
 * What every gated screen takes from Koin: who has Premium, buying it and its price, over one [billing]. As it stands, a debug build has everything
 * open and a release build nothing, like the app on a phone without a store; a test that needs one or the other passes its own [subscriptions].
 */
fun premiumTestModule(
    billing: BillingManager = NoStoreBillingManager(),
    subscriptions: () -> SubscriptionManager = { testSubscriptions(billing = billing, isDebug = { isDebugBuild() }) },
): Module = module { premiumTestBindings(billing, subscriptions) }

fun Module.premiumTestBindings(
    billing: BillingManager = NoStoreBillingManager(),
    subscriptions: () -> SubscriptionManager = { testSubscriptions(billing = billing, isDebug = { isDebugBuild() }) },
) {
    single<BillingManager> { billing }
    single { subscriptions() }
    single { PurchaseViewModel { billing } }
    single { PremiumPriceViewModel { billing } }
}
