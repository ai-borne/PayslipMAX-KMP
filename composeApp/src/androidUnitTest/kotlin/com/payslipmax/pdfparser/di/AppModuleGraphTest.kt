package com.payslipmax.pdfparser.di

import com.payslipmax.pdfparser.domain.AppIntegrityChecker
import com.payslipmax.pdfparser.onboarding.OnboardingStorage
import com.payslipmax.pdfparser.rating.RatingPromptManager
import com.payslipmax.pdfparser.repository.AuditHistoryUpdater
import com.payslipmax.pdfparser.repository.PayslipStore
import com.payslipmax.pdfparser.repository.PrivateCopies
import com.payslipmax.pdfparser.telemetry.InstallationIdStorage
import com.payslipmax.pdfparser.ui.PayslipViewModel
import com.payslipmax.pdfparser.ui.representation.RepresentationViewModel
import com.payslipmax.pdfparser.ui.screens.PayAuditViewModel
import com.payslipmax.pdfparser.ui.screens.guide.GuideNotesViewModel
import com.payslipmax.pdfparser.ui.screens.guide.GuideSearchViewModel
import com.payslipmax.pdfparser.ui.screens.guide.part2.bank.BankViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.dsl.module
import org.koin.test.verify.definition
import org.koin.test.verify.injectedParameters
import org.koin.test.verify.verify
import kotlin.test.Test

/**
 * Static check of the whole production graph (`sharedModule` + `appModule`): every constructor parameter
 * of every declared binding must itself be declared, or listed here as a type the class defaults. A binding
 * that grows a new required dependency without a definition fails here, at test time, not as a runtime
 * `NoDefinitionFoundException` on first screen open. [AppKoinModulesTest] covers actual resolution.
 */
@OptIn(KoinExperimentalAPI::class)
class AppModuleGraphTest {
    @Test
    fun everyBindingsConstructorDependenciesAreDeclared() {
        module { includes(sharedModule, appModule) }.verify(
            extraTypes =
                listOf(
                    CoroutineDispatcher::class,
                    InstallationIdStorage::class,
                    AppIntegrityChecker::class,
                    RatingPromptManager::class,
                    OnboardingStorage::class,
                    Function0::class,
                    Function1::class,
                    Function2::class,
                ),
            // Each for these classes alone, so another class that takes one is still caught: Pay Audit defaults a three-argument function, and the
            // scope of the store and the updater is bound under a name, which this check does not see (PayslipStoreWiringTest resolves it).
            injections =
                injectedParameters(
                    definition<PayAuditViewModel>(Function3::class),
                    definition<PayslipStore>(CoroutineScope::class),
                    definition<AuditHistoryUpdater>(CoroutineScope::class),
                    // Its list is written out in the binding (PrivateCopiesTest and DataToolsWiringTest check what is on it).
                    definition<PrivateCopies>(List::class),
                    // The count of wipes, which each binding takes from the one DataWiper (docs/Plan/17 P10).
                    definition<PayslipViewModel>(StateFlow::class),
                    definition<RepresentationViewModel>(StateFlow::class),
                    definition<GuideNotesViewModel>(StateFlow::class),
                    definition<GuideSearchViewModel>(StateFlow::class),
                    definition<BankViewModel>(StateFlow::class),
                ),
        )
    }
}
