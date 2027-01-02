package com.payslipmax.pdfparser

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ActivityScenario
import com.payslipmax.pdfparser.billing.BillingManager
import com.payslipmax.pdfparser.crypto.CryptoHelper
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.di.correctionModule
import com.payslipmax.pdfparser.di.dataToolsModule
import com.payslipmax.pdfparser.di.historyModule
import com.payslipmax.pdfparser.di.modelDownloadModule
import com.payslipmax.pdfparser.di.payslipStoreModule
import com.payslipmax.pdfparser.di.premiumModule
import com.payslipmax.pdfparser.insights.gemma.GemmaBaseModelInstaller
import com.payslipmax.pdfparser.parser.PdfParser
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.DataWiper
import com.payslipmax.pdfparser.repository.FinancialIntelligenceRepository
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.repository.StoredDataGate
import com.payslipmax.pdfparser.testing.FakeBillingManager
import com.payslipmax.pdfparser.testing.FakeGemmaBaseModelInstaller
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.backupViewModelTestModule
import com.payslipmax.pdfparser.testing.preferencesTestModule
import com.payslipmax.pdfparser.testing.testAppModule
import com.payslipmax.pdfparser.ui.settings.testPreferences
import com.payslipmax.pdfparser.ui.theme.AppStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.koin.core.context.loadKoinModules
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest

/**
 * The real [MainActivity] over the real Koin graph, which a test can really rebuild, as a dark-mode switch does. Only the database, the PDF engine,
 * the app store and the model store are made up.
 */
abstract class RealAppHarness {
    // Empty: the activity is launched by the test, after its fakes are in Koin.
    @get:Rule
    val composeRule = createEmptyComposeRule()

    protected val dao = FakePayslipDao()

    /** What the app reads from; a test may wrap [dao]. */
    protected open val database: PayslipDao get() = dao

    /** The app store, which never answers unless a test lets it. */
    protected val store = FakeBillingManager()
    protected lateinit var activity: ActivityScenario<MainActivity>

    @BeforeTest
    fun startAFreshProcess() =
        loadKoinModules(
            listOf(
                testAppModule(),
                modelDownloadModule(),
                payslipStoreModule(),
                correctionModule(),
                historyModule(),
                dataToolsModule(),
                premiumModule(),
                preferencesTestModule { testPreferences(dao) },
                backupViewModelTestModule(Dispatchers.Unconfined),
                module {
                    single<PayslipDao> { database }
                    single<PdfParser> { FakePdfParser() }
                    single<BillingManager> { store }
                    single { PayslipRepository(get(), get(), Dispatchers.Unconfined) }
                    single { FinancialIntelligenceRepository(get(), Dispatchers.Unconfined) }
                    single { AppSettingsStore(get()) }
                    single { StoredDataGate() }
                    // The app's own, but for the database file, which a fake does not have.
                    single { DataWiper(get(), get(), get(), get(), database = {}) }
                    single<GemmaBaseModelInstaller> { FakeGemmaBaseModelInstaller() }
                },
            ),
        )

    @AfterTest
    fun closeTheApp() {
        activity.close()
        stopKoin()
    }

    protected fun launch() {
        activity = ActivityScenario.launch(MainActivity::class.java)
    }

    protected fun isShown(text: String) = composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    /** The payslips are decrypted on a real background thread, so the screen is waited for, not assumed. */
    protected fun waitFor(text: String) = composeRule.waitUntil(WAIT_MS) { isShown(text) }

    protected fun tap(text: String) {
        waitFor(text)
        composeRule.onAllNodesWithText(text).onFirst().performClick()
        composeRule.waitForIdle()
    }

    /** Not by position: on this small screen the card with Apply lies over the lines, and the last keys of the PIN pad are outside it. */
    protected fun press(text: String) {
        composeRule.onNode(hasText(text) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
    }

    protected fun setPin() = runBlocking { dao.insertSettings(AppSettingsEntity(isLockEnabled = true, appPinHash = CryptoHelper.sha256(PIN))) }

    protected fun typePin() {
        waitFor(AppStrings.lockScreenTitle)
        PIN.forEach { press(it.toString()) }
    }

    protected fun pressBack() {
        activity.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
    }

    protected fun openHistory() {
        tap(AppStrings.navigationHistory)
        waitForTheList()
    }

    protected fun waitForTheList() =
        composeRule.waitUntil(WAIT_MS) { composeRule.onAllNodes(hasScrollToIndexAction()).fetchSemanticsNodes().isNotEmpty() }

    /** False when the list has no such row, for example because its year is closed. */
    protected fun scrollListTo(text: String): Boolean {
        waitForTheList()
        return try {
            composeRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(text))
            true
        } catch (_: AssertionError) {
            false
        }
    }

    protected companion object {
        const val PIN = "2580"
        const val WAIT_MS = 10_000L
    }
}
