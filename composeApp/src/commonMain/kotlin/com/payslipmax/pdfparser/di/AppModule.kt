package com.payslipmax.pdfparser.di

import com.payslipmax.pdfparser.insights.gemma.GemmaBaseModelInstaller
import com.payslipmax.pdfparser.insights.gemma.provideGemmaBaseModelInstaller
import com.payslipmax.pdfparser.onboarding.OnboardingManager
import com.payslipmax.pdfparser.ui.PayslipViewModel
import com.payslipmax.pdfparser.ui.backup.BackupRestoreViewModel
import com.payslipmax.pdfparser.ui.screens.PayAuditViewModel
import com.payslipmax.pdfparser.ui.screens.guide.isGuideEnabled
import com.payslipmax.pdfparser.ui.screens.guide.part2.isPart2Enabled
import com.payslipmax.pdfparser.ui.screens.guide.preclaim.isPreClaimEnabled
import org.koin.core.module.Module
import org.koin.dsl.module

val appModule =
    module {
        // With the kill switch off the Guide is left out, so R8 removes all Guide code (only the bundle asset ships).
        if (isGuideEnabled()) includes(guideModule)
        // Dark launch (LaunchFlags.PRECLAIM_ENABLED): off, the pre-claim ViewModel is not bound and R8 drops it.
        if (isPreClaimEnabled()) includes(preClaimModule)
        // Dark launch (LaunchFlags.PART2_ENABLED): off, the Learn model is not bound and R8 drops it.
        if (isPart2Enabled()) includes(part2Module())
        includes(billingModule(), supportModule(), representationModule(), settingsModule())
        // One installer for every PayslipViewModel: the iOS installer publishes its progress
        // through process-wide statics, so a second instance would orphan the first's subscriber.
        single<GemmaBaseModelInstaller> { provideGemmaBaseModelInstaller() }
        // One manager so App, Dashboard and Pay Audit read and write the same first-run flags.
        single { OnboardingManager() }
        factory {
            PayslipViewModel(
                repository = get(),
                settingsStore = get(),
                financialIntelligenceRepository = get(),
                gemmaBaseModelInstaller = get(),
                gemmaInstallTelemetry = get(),
                billingManager = get(),
            )
        }
        factory { PayAuditViewModel() }
        // One per process (docs/Plan/14a P7): a backup or restore outlives the sheet, Settings and the app lock, and its result waits there.
        single { BackupRestoreViewModel(get(), get(), get(), get()) }
    }

/**
 * The single module list both platforms start Koin with (Android's `PayslipApplication`, iOS's
 * `ensureKoin`), so a binding added once exists on both. [platformModules] load last, so a platform or
 * build variant can add bindings or replace a default.
 */
fun appKoinModules(platformModules: List<Module> = emptyList()): List<Module> = listOf(sharedModule, appModule) + platformModules
