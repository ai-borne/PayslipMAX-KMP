package com.payslipmax.pdfparser.ui

import com.payslipmax.pdfparser.billing.BillingManager
import com.payslipmax.pdfparser.billing.provideBillingManager
import com.payslipmax.pdfparser.domain.AppIntegrityChecker
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.domain.provideAppIntegrityChecker
import com.payslipmax.pdfparser.insights.OptimizationResult
import com.payslipmax.pdfparser.rating.RatingPromptManager
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.FinancialIntelligenceRepository
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.subscription.isFreeLaunchModePlatform
import com.payslipmax.pdfparser.telemetry.CrashReporter
import com.payslipmax.pdfparser.telemetry.provideCrashReporter

/** The one place tests build a [PayslipViewModel], so a new collaborator is added here and not in every test (docs/Plan/17 P7). */
fun testPayslipViewModel(
    repository: PayslipRepository,
    settingsStore: AppSettingsStore,
    financialIntelligenceRepository: FinancialIntelligenceRepository? = null,
    appIntegrityChecker: AppIntegrityChecker = provideAppIntegrityChecker(),
    billingManager: BillingManager = provideBillingManager(),
    isFreeLaunchModeProvider: () -> Boolean = { isFreeLaunchModePlatform() },
    ratingPromptManager: RatingPromptManager = RatingPromptManager(),
    crashReporter: CrashReporter = provideCrashReporter(),
) = PayslipViewModel(
    repository = repository,
    settingsStore = settingsStore,
    financialIntelligenceRepository = financialIntelligenceRepository,
    appIntegrityChecker = appIntegrityChecker,
    billingManager = billingManager,
    isFreeLaunchModeProvider = isFreeLaunchModeProvider,
    ratingPromptManager = ratingPromptManager,
    crashReporter = crashReporter,
)

/** What the screens read, so these tests ask the same question before and after the list and the month move to their own owner. */
val PayslipViewModel.shownList: List<ParsedPayslip> get() = uiState.value.payslips
val PayslipViewModel.shownMonth: ParsedPayslip? get() = uiState.value.selectedPayslip
val PayslipViewModel.shownTax: OptimizationResult? get() = uiState.value.taxOptimizationResult
