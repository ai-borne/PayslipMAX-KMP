package com.payslipmax.pdfparser.ui.premium

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.payslipmax.pdfparser.subscription.FeatureGate
import com.payslipmax.pdfparser.subscription.SubscriptionManager
import org.koin.compose.koinInject

/** Whether [gate] is open, for a screen that stays open: it is drawn again when the store, the stored flag or the override changes the answer. */
@Composable
fun rememberHasAccess(
    gate: FeatureGate,
    subscriptions: SubscriptionManager = koinInject(),
): Boolean {
    val access = remember(gate, subscriptions) { subscriptions.access(gate) }
    val isOpen by access.collectAsState(initial = remember(gate, subscriptions) { subscriptions.hasAccess(gate) })
    return isOpen
}

/** Reads the price each time `App` is built, so that Settings and Insights have one before the upgrade sheet is opened. */
@Composable
internal fun ReadPremiumPriceAtLaunch(prices: PremiumPriceViewModel = koinInject()) = LaunchedEffect(prices) { prices.refresh() }
