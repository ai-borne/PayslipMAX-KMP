package com.payslipmax.pdfparser.di

import com.payslipmax.pdfparser.subscription.SubscriptionManager
import com.payslipmax.pdfparser.ui.premium.PremiumPriceViewModel
import com.payslipmax.pdfparser.ui.premium.PurchaseViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.koin.core.module.Module
import org.koin.core.qualifier.named
import org.koin.dsl.module
import org.koin.dsl.onClose

/** Where the owner of access listens to the store and the settings row: as long as the app, longer than any screen. */
internal val premiumScope = named("premiumScope")

/**
 * Premium (docs/Plan/17 P11): who has it, buying it and its price. Each is a `single`: two owners of access would disagree about the developer
 * override and both write the flag, a purchase must outlive its sheet, and every screen shows one price. None holds a billing manager for itself;
 * they ask the [com.payslipmax.pdfparser.billing.BillingSource] of `billingModule`, so none keeps a stand-in.
 */
fun premiumModule(): Module =
    module {
        single(premiumScope) { CoroutineScope(SupervisorJob() + Dispatchers.Default) } onClose { it?.cancel() }
        single { SubscriptionManager(settingsStore = get(), billing = get(), scope = get(premiumScope)) }
        single { PurchaseViewModel(billing = get()) }
        single { PremiumPriceViewModel(billing = get()) }
    }
