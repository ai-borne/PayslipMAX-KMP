package com.payslipmax.pdfparser.ui.premium

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.billing.BillingManager
import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.subscription.DevOverride
import com.payslipmax.pdfparser.subscription.FeatureGate
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.ui.hasAccess
import com.payslipmax.pdfparser.ui.setDevOverride
import com.payslipmax.pdfparser.ui.testPayslipViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel

/**
 * Premium over a test's own database and store, as a store build decides it. The one place in these tests that knows which class answers, so they
 * stay the same when it changes (docs/Plan/17 P11).
 */
class TestPremium(
    dao: PayslipDao,
    billing: BillingManager,
    settingsStore: AppSettingsStore = AppSettingsStore(dao),
) {
    val viewModel =
        testPayslipViewModel(PayslipRepository(dao, FakePdfParser(), Dispatchers.Unconfined), settingsStore, billingManager = billing)
            .also { it.setDevOverride(DevOverride.FOLLOW_FLAG) }

    /** The one answer that every gate gives now; the gates never differ. */
    val isOpen: Boolean get() = FeatureGate.values().map { viewModel.hasAccess(it) }.distinct().single()

    fun close() = viewModel.viewModelScope.cancel()
}
