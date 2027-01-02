package com.payslipmax.pdfparser.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.insights.ProjectionMath
import com.payslipmax.pdfparser.insights.timeline.PayMonth
import com.payslipmax.pdfparser.onboarding.OnboardingManager
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.testing.FakeCrashReporter
import com.payslipmax.pdfparser.testing.FakeGuideRepository
import com.payslipmax.pdfparser.testing.FakeOnboardingStorage
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.WatchedCorrectionsDao
import com.payslipmax.pdfparser.testing.WatchedPayslipsDao
import com.payslipmax.pdfparser.ui.PayslipViewModel
import com.payslipmax.pdfparser.ui.backup.BackupViewModelHarness
import com.payslipmax.pdfparser.ui.corrections.testCorrections
import com.payslipmax.pdfparser.ui.datatools.TestDataTools
import com.payslipmax.pdfparser.ui.history.testHistory
import com.payslipmax.pdfparser.ui.premium.premiumTestModule
import com.payslipmax.pdfparser.ui.screens.guide.GuideViewModel
import com.payslipmax.pdfparser.ui.settings.testPreferences
import com.payslipmax.pdfparser.ui.testPayslipViewModel
import com.payslipmax.pdfparser.ui.theme.AppStringsPremium
import com.payslipmax.pdfparser.ui.theme.AppStringsTaxPlanner
import com.payslipmax.pdfparser.ui.theme.PayAuditVerdictStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.koin.compose.KoinIsolatedContext
import org.koin.core.KoinApplication
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.assertTrue

/** Every screen that follows the app-wide chosen month, over one view model and one fake database (docs/Plan/17 P7). */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTestApi::class)
abstract class MonthScreenHarness {
    protected val dao = FakePayslipDao()
    protected val watched = WatchedPayslipsDao(dao)
    protected val correctionsDao = WatchedCorrectionsDao(watched)
    protected val parser = FakePdfParser()
    protected lateinit var viewModel: PayslipViewModel
    protected val history by lazy { viewModel.testHistory() }
    internal val backup = BackupViewModelHarness()
    protected val tools by lazy { TestDataTools(viewModel.repository, viewModel.settingsStore) }
    protected val reparse by lazy { tools.reparse(viewModel) }
    private lateinit var koin: KoinApplication

    @BeforeTest
    fun setUpScreens() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        koin =
            koinApplication {
                modules(
                    premiumTestModule(),
                    module {
                        val seen = FakeOnboardingStorage(hasCompletedOnboarding = true, hasSeenUploadCoachmark = true, hasSeenPayAuditIntro = true)
                        single { OnboardingManager(seen) }
                        single { testPreferences(dao) }
                        single { GuideViewModel(FakeGuideRepository(), FakeCrashReporter(), UnconfinedTestDispatcher()) }
                        single { backup.viewModel }
                        single { viewModel.testCorrections() }
                        single { history }
                        single { tools.wiper }
                        single { tools.wipe }
                        single { reparse }
                        factory { PayAuditViewModel(dispatcher = UnconfinedTestDispatcher()) }
                    },
                )
            }
    }

    @AfterTest
    fun tearDownScreens() {
        viewModel.viewModelScope.cancel()
        backup.clear()
        koin.close()
        Dispatchers.resetMain()
    }

    protected fun startAppWith(vararg payslips: ParsedPayslip) {
        runBlocking { payslips.forEach { dao.insertPayslip(it.toEncryptedEntity()) } }
        viewModel = testPayslipViewModel(PayslipRepository(correctionsDao, parser, Dispatchers.Unconfined), AppSettingsStore(dao))
    }

    protected fun ComposeUiTest.open(reader: MonthReader) = openScreen { reader.Screen(viewModel) }

    protected fun ComposeUiTest.openScreen(screen: @Composable () -> Unit) = setContent { KoinIsolatedContext(koin) { screen() } }

    /** The screen prints what only [payslip] has. */
    protected fun ComposeUiTest.assertShows(
        reader: MonthReader,
        payslip: ParsedPayslip,
    ) {
        waitForIdle()
        reader.textsFor(payslip).forEach { text -> assertTrue(isShown(text), "$reader should show \"$text\"") }
    }

    protected fun ComposeUiTest.isShown(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
}

/** The screens that read the chosen month, each with the texts that prove which payslip it is showing. */
enum class MonthReader {
    DASHBOARD {
        @Composable
        override fun Screen(viewModel: PayslipViewModel) = DashboardScreen(viewModel = viewModel, onPickPdf = {})

        override fun textsFor(payslip: ParsedPayslip) = listOf(payslip.monthName, "₹${formatAmount(payslip.dsopBalance)}")
    },
    TAX_PLANNER {
        @Composable
        override fun Screen(viewModel: PayslipViewModel) = TaxPlanningScreen(viewModel = viewModel, onBack = {})

        override fun textsFor(payslip: ParsedPayslip) = listOf("${AppStringsTaxPlanner.dataAsOfPrefix}${payslip.monthName} ${payslip.year}")
    },
    DSOP_PLANNER {
        @Composable
        override fun Screen(viewModel: PayslipViewModel) = RetirementPlanningScreen(viewModel = viewModel, onBack = {})

        // The screen prints no month; its one-year projection of this month's balance tells the payslips apart.
        override fun textsFor(payslip: ParsedPayslip): List<String> {
            val inOneYear = ProjectionMath.calculateProjection(payslip.dsopBalance, LOWEST_CONTRIBUTION, 1).projectedBalance
            return listOf("₹${(inOneYear / LAKH).toString().take(4)} L")
        }
    },
    RETIREMENT_CALCULATORS {
        @Composable
        override fun Screen(viewModel: PayslipViewModel) = RetirementCalculatorsScreen(viewModel = viewModel, onBack = {})

        override fun textsFor(payslip: ParsedPayslip) =
            listOf(AppStringsPremium.retCalcBasisLabel(formatPayMonth(payslip.payMonth)), payslip.dsopBalance.toLong().toString())
    },
    INSIGHTS {
        @Composable
        override fun Screen(viewModel: PayslipViewModel) = InsightsScreen(viewModel = viewModel, onNavigateTo = {})

        override fun textsFor(payslip: ParsedPayslip) = listOf("${payslip.monthName} ${payslip.year}")
    },
    PAY_AUDIT {
        @Composable
        override fun Screen(viewModel: PayslipViewModel) = PayAuditScreen(viewModel = viewModel, onBack = {}, onNavigateTo = {})

        override fun textsFor(payslip: ParsedPayslip) = listOf(formatPayMonth(payslip.payMonth) + PayAuditVerdictStrings.dropdownSuffix)
    }, ;

    @Composable
    abstract fun Screen(viewModel: PayslipViewModel)

    abstract fun textsFor(payslip: ParsedPayslip): List<String>

    protected val ParsedPayslip.dsopBalance: Double get() = taxAndSavings?.dsopFund?.closingBalance ?: 0.0
    protected val ParsedPayslip.payMonth: PayMonth get() = PayMonth(year, monthNum)

    protected companion object {
        const val LOWEST_CONTRIBUTION = 6000.0
        const val LAKH = 100_000.0
    }
}
