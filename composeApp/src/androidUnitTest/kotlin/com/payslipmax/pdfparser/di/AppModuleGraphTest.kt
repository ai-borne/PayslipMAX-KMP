package com.payslipmax.pdfparser.di

import com.payslipmax.pdfparser.domain.AppIntegrityChecker
import com.payslipmax.pdfparser.insights.gemma.GemmaModelStorageManager
import com.payslipmax.pdfparser.onboarding.OnboardingStorage
import com.payslipmax.pdfparser.rating.RatingPromptManager
import com.payslipmax.pdfparser.telemetry.GemmaInstallTelemetry
import com.payslipmax.pdfparser.telemetry.InstallationIdStorage
import com.payslipmax.pdfparser.ui.screens.PayAuditViewModel
import kotlinx.coroutines.CoroutineDispatcher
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
                    GemmaModelStorageManager::class,
                    InstallationIdStorage::class,
                    GemmaInstallTelemetry::class,
                    AppIntegrityChecker::class,
                    RatingPromptManager::class,
                    OnboardingStorage::class,
                    Function0::class,
                    Function1::class,
                    Function2::class,
                ),
            // Only Pay Audit defaults a three-argument function. Listed for it alone, so another class that takes one is still caught.
            injections = injectedParameters(definition<PayAuditViewModel>(Function3::class)),
        )
    }
}
