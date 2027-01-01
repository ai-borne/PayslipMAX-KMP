package com.payslipmax.pdfparser

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.di.appKoinModules
import com.payslipmax.pdfparser.di.settingsModule
import com.payslipmax.pdfparser.insights.gemma.BaseModelInstallState
import com.payslipmax.pdfparser.insights.gemma.GemmaBaseModelInstaller
import com.payslipmax.pdfparser.parser.PdfParser
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.FinancialIntelligenceRepository
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.telemetry.GemmaInstallTelemetry
import com.payslipmax.pdfparser.testing.FakeGemmaBaseModelInstaller
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.MockGemmaInstallTelemetry
import com.payslipmax.pdfparser.testing.testAppModule
import com.payslipmax.pdfparser.ui.PayslipViewModel
import com.payslipmax.pdfparser.ui.settings.PreferencesViewModel
import com.payslipmax.pdfparser.ui.theme.GemmaModelStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.Rule
import org.koin.compose.KoinIsolatedContext
import org.koin.core.KoinApplication
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest

/**
 * The AI model download as the officer meets it: the real `App` over the real Koin graph, with only the database, the store's installer and
 * Firebase replaced (docs/Plan/17 P6). [openActivity] does what `MainActivity.onCreate` does, so calling it twice is what a dark-mode switch
 * does to the app.
 */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class AppModelDownloadHarness {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val main = StandardTestDispatcher(TestCoroutineScheduler())

    // The settings have a clock of their own: Compose's waitForIdle also runs Main's, and would let the database answer.
    private val storage = StandardTestDispatcher(TestCoroutineScheduler())
    private val dao = FakePayslipDao()
    private val slowDao =
        object : PayslipDao by dao {
            override fun getSettingsFlow() = dao.getSettingsFlow().flowOn(storage)
        }
    protected val installer = FakeGemmaBaseModelInstaller()
    protected val telemetry = MockGemmaInstallTelemetry()
    protected lateinit var koin: KoinApplication
    private val activities = mutableListOf<PayslipViewModel>()
    private var current by mutableStateOf<PayslipViewModel?>(null)

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(main)
        val leaves =
            module {
                single<PayslipDao> { slowDao }
                single<PdfParser> { FakePdfParser() }
                single { PayslipRepository(get(), get(), Dispatchers.Unconfined) }
                single { FinancialIntelligenceRepository(get()) }
                single { AppSettingsStore(get()) }
                single<GemmaBaseModelInstaller> { installer }
                single<GemmaInstallTelemetry> { telemetry }
            }
        // settingsModule() again, because `appModule` keeps the singles it built for an earlier test.
        koin = koinApplication { modules(appKoinModules(listOf(testAppModule(), settingsModule(), leaves))) }
        composeRule.setContent {
            current?.let { viewModel ->
                KoinIsolatedContext(koin) {
                    key(viewModel) { App(viewModel = viewModel, onPickPdf = {}, onOpenPdf = { _, _ -> }) }
                }
            }
        }
    }

    @AfterTest
    fun tearDown() {
        val scopes = activities.map { it.viewModelScope } + koin.koin.get<PreferencesViewModel>().viewModelScope
        scopes.forEach { it.cancel() }
        readDatabase()
        koin.close()
        Dispatchers.resetMain()
    }

    protected fun store(settings: AppSettingsEntity) = runBlocking { dao.insertSettings(settings) }

    protected fun settle() {
        main.scheduler.runCurrent()
        composeRule.waitForIdle()
    }

    protected fun readDatabase() =
        repeat(2) {
            storage.scheduler.runCurrent()
            main.scheduler.runCurrent()
        }

    protected fun openActivity(newViewModel: () -> PayslipViewModel = { koin.koin.get() }): PayslipViewModel {
        koin.koin.get<PreferencesViewModel>()
        return newViewModel().also {
            activities += it
            current = it
            settle()
        }
    }

    protected fun launchApp(settings: AppSettingsEntity = AppSettingsEntity()): PayslipViewModel {
        store(settings)
        return openActivity().also {
            readDatabase()
            settle()
        }
    }

    protected fun report(state: BaseModelInstallState) {
        installer.emit(state)
        settle()
    }

    protected fun assertShown(text: String) = composeRule.onNodeWithText(text).assertExists()

    protected fun bannerIsShown() = composeRule.onAllNodesWithContentDescription(GemmaModelStrings.gemmaModelDismissAction).fetchSemanticsNodes().isNotEmpty()

    protected fun tapDismiss() {
        composeRule.onNodeWithContentDescription(GemmaModelStrings.gemmaModelDismissAction).performClick()
        settle()
    }

    protected fun sentEvents() = telemetry.loggedEvents.map { it.first }

    protected companion object {
        const val RAW_ERROR = "made-up raw error at /made/up/path"
    }
}
