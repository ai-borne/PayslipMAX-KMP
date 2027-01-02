package com.payslipmax.pdfparser.ui

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.billing.BillingManager
import com.payslipmax.pdfparser.billing.provideBillingManager
import com.payslipmax.pdfparser.domain.AppIntegrityChecker
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.domain.provideAppIntegrityChecker
import com.payslipmax.pdfparser.insights.OptimizationResult
import com.payslipmax.pdfparser.rating.RatingPromptManager
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.AuditHistoryUpdater
import com.payslipmax.pdfparser.repository.FinancialIntelligenceRepository
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.repository.PayslipStore
import com.payslipmax.pdfparser.subscription.isFreeLaunchModePlatform
import com.payslipmax.pdfparser.telemetry.CrashReporter
import com.payslipmax.pdfparser.telemetry.provideCrashReporter
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.ui.datatools.TestDataTools
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.job

/** The one place tests build a [PayslipViewModel], so a new collaborator is added here and not in every test (docs/Plan/17 P7). Its store ends with it, unless a test
 * passes the [payslipStore] that outlives it in the app. */
fun testPayslipViewModel(
    repository: PayslipRepository,
    settingsStore: AppSettingsStore,
    financialIntelligenceRepository: FinancialIntelligenceRepository? = null,
    appIntegrityChecker: AppIntegrityChecker = provideAppIntegrityChecker(),
    billingManager: BillingManager = provideBillingManager(),
    isFreeLaunchModeProvider: () -> Boolean = { isFreeLaunchModePlatform() },
    ratingPromptManager: RatingPromptManager = RatingPromptManager(),
    crashReporter: CrashReporter = provideCrashReporter(),
    payslipStore: PayslipStore? = null,
    dataTools: TestDataTools = TestDataTools(repository, settingsStore),
): PayslipViewModel {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val store = payslipStore ?: PayslipStore(repository, scope)
    val audit = financialIntelligenceRepository ?: FinancialIntelligenceRepository(FakePayslipDao(), Dispatchers.Unconfined)
    return PayslipViewModel(
        repository = repository,
        settingsStore = settingsStore,
        payslipStore = store,
        auditHistory = AuditHistoryUpdater(store, repository, audit, dataTools.gate, scope),
        gate = dataTools.gate,
        wipes = dataTools.wiper.wipes,
        financialIntelligenceRepository = financialIntelligenceRepository,
        appIntegrityChecker = appIntegrityChecker,
        billingManager = billingManager,
        isFreeLaunchModeProvider = isFreeLaunchModeProvider,
        ratingPromptManager = ratingPromptManager,
        crashReporter = crashReporter,
    ).also { it.viewModelScope.coroutineContext.job.invokeOnCompletion { scope.cancel() } }
}

/** What the screens read, in one place for all tests. */
val PayslipViewModel.shownList: List<ParsedPayslip> get() = storedPayslips.value.payslips
val PayslipViewModel.shownMonth: ParsedPayslip? get() = storedPayslips.value.selected
val PayslipViewModel.shownTax: OptimizationResult? get() = taxPlan.value?.result
