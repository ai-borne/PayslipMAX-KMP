package com.payslipmax.pdfparser.testing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import com.payslipmax.pdfparser.billing.BillingManager
import com.payslipmax.pdfparser.di.supportModule
import com.payslipmax.pdfparser.onboarding.OnboardingManager
import com.payslipmax.pdfparser.onboarding.OnboardingStorage
import com.payslipmax.pdfparser.part2.data.InMemoryLastBackupStorage
import com.payslipmax.pdfparser.repository.BackupTelemetry
import com.payslipmax.pdfparser.repository.PayslipBackupService
import com.payslipmax.pdfparser.repository.StoredDataGate
import com.payslipmax.pdfparser.telemetry.InstallationIdManager
import com.payslipmax.pdfparser.ui.backup.BackupRestoreViewModel
import com.payslipmax.pdfparser.ui.datatools.dataToolsTestBindings
import com.payslipmax.pdfparser.ui.modeldownload.testModelDownload
import com.payslipmax.pdfparser.ui.premium.premiumTestBindings
import com.payslipmax.pdfparser.ui.screens.PayAuditEngine
import com.payslipmax.pdfparser.ui.screens.PayAuditViewModel
import com.payslipmax.pdfparser.ui.screens.guide.GuideViewModel
import com.payslipmax.pdfparser.ui.settings.PreferencesViewModel
import com.payslipmax.pdfparser.ui.settings.testPreferences
import com.payslipmax.pdfparser.ui.support.EmailSender
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.koin.compose.KoinIsolatedContext
import org.koin.core.module.Module
import org.koin.dsl.koinApplication
import org.koin.dsl.module

/**
 * Test double for the app's injected collaborators: a fake onboarding storage and a Pay Audit ViewModel
 * running a fake [payAuditEngine] on an unconfined dispatcher.
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun testAppModule(
    storage: OnboardingStorage = FakeOnboardingStorage(hasCompletedOnboarding = true, hasSeenUploadCoachmark = true, hasSeenPayAuditIntro = true),
    payAuditEngine: PayAuditEngine? = null,
): Module =
    module {
        single { OnboardingManager(storage) }
        // App, Dashboard and the payslip take theme and profile from it. A test that stores settings adds preferencesTestModule after this one.
        single { testPreferences() }
        // App asks for the AI model at launch and draws its banner; Settings' sandbox simulates it.
        single { testModelDownload() }
        // App drops a half-filled Guide form at a wipe, and Settings' rows start the jobs. A test that stores payslips binds its own.
        dataToolsTestBindings()
        // Every gated screen asks who has Premium, and App waits for the answer.
        premiumTestBindings()
        // App() warms the Guide up after launch (GuideWarmUp), so any test that renders App resolves it, over a fake bundle.
        single { GuideViewModel(FakeGuideRepository(), FakeCrashReporter(), UnconfinedTestDispatcher()) }
        factory {
            if (payAuditEngine != null) {
                PayAuditViewModel(engine = payAuditEngine, dispatcher = UnconfinedTestDispatcher())
            } else {
                PayAuditViewModel(dispatcher = UnconfinedTestDispatcher())
            }
        }
    }

/**
 * The app's one preferences model (docs/Plan/17 P5), which every tree needs for its theme and Settings for its rows. Built when first asked
 * for, so a test may declare this module before it has replaced the Main dispatcher.
 */
fun preferencesTestModule(preferences: () -> PreferencesViewModel = { testPreferences() }): Module = module { single { preferences() } }

/** The app's one AI model download (docs/Plan/17 P6) over a fake store. Built when first asked for, as above. Settings and `App` need it. */
fun modelDownloadTestModule(): Module = module { single { testModelDownload() } }

/**
 * The app's one backup view model (docs/Plan/14a P7), which Settings' Data Management section takes from Koin, over fakes: a screen
 * test that renders Settings binds this, or the section cannot resolve it.
 */
fun backupViewModelTestModule(dispatcher: CoroutineDispatcher): Module =
    module {
        single {
            val dao = FakePayslipDao()
            BackupRestoreViewModel(PayslipBackupService(dao, dispatcher), FakeBackupFiles(), BackupTelemetry(FakeCrashReporter(), dao), InMemoryLastBackupStorage(), StoredDataGate())
        }
    }

/**
 * What Settings' Help section and footer take from Koin (docs/Plan/17 P3): the app's own issue reporter binding, over a fake mail app,
 * purchase and installation ID. A screen test that renders Settings binds these, or the section cannot resolve it. Two modules, not one
 * with `includes`: Koin loads an included module last, so the real mail app would replace the fake.
 */
fun supportTestModules(
    emailSender: EmailSender = EmailSender { _, _, _ -> },
    billingManager: BillingManager = FakeBillingManager(),
    installationIds: InstallationIdManager = InstallationIdManager(FakeInstallationIdStorage()),
): Array<Module> =
    arrayOf(
        supportModule(),
        module {
            single { emailSender }
            single { billingManager }
            single { installationIds }
        },
    )

/**
 * Runs [content] against an isolated Koin built from [modules]. It never touches the process-wide Koin, so
 * it cannot clash with the one Robolectric's Application starts, and `koinInject()` inside resolves here.
 */
@Composable
fun WithTestKoin(
    vararg modules: Module,
    content: @Composable () -> Unit,
) {
    val application = remember { koinApplication { modules(*modules) } }
    DisposableEffect(application) { onDispose { application.close() } }
    KoinIsolatedContext(application, content)
}
