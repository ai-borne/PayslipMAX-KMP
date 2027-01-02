package com.payslipmax.pdfparser.testing

import com.payslipmax.pdfparser.billing.BillingManager
import com.payslipmax.pdfparser.billing.NoStoreBillingManager
import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.subscription.SubscriptionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/**
 * The one place tests build the owner of access, so a new collaborator is added here and not in every test (docs/Plan/17 P11). As it stands it is a
 * store build, without free launch, on a phone that never stored anything and has no store to ask. In [scope] it reads and writes at once.
 */
fun testSubscriptions(
    dao: PayslipDao = FakePayslipDao(),
    billing: BillingManager = NoStoreBillingManager(),
    settingsStore: AppSettingsStore = AppSettingsStore(dao),
    scope: CoroutineScope = CoroutineScope(Dispatchers.Unconfined),
    isDebug: () -> Boolean = { false },
    isFreeLaunch: () -> Boolean = { false },
    isTestFlight: () -> Boolean = { false },
) = SubscriptionManager(
    settingsStore = settingsStore,
    billing = { billing },
    scope = scope,
    isDebugBuildProvider = isDebug,
    isFreeLaunchModeProvider = isFreeLaunch,
    isTestFlightBuildProvider = isTestFlight,
)
