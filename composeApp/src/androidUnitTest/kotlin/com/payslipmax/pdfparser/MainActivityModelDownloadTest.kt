package com.payslipmax.pdfparser

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.di.correctionModule
import com.payslipmax.pdfparser.di.historyModule
import com.payslipmax.pdfparser.di.modelDownloadModule
import com.payslipmax.pdfparser.di.payslipStoreModule
import com.payslipmax.pdfparser.insights.gemma.AndroidGemmaBaseModelInstaller
import com.payslipmax.pdfparser.insights.gemma.GemmaBaseModelInstaller
import com.payslipmax.pdfparser.parser.PdfParser
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.FinancialIntelligenceRepository
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.testing.FakeGemmaBaseModelInstaller
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.preferencesTestModule
import com.payslipmax.pdfparser.testing.testAppModule
import com.payslipmax.pdfparser.ui.settings.testPreferences
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.runner.RunWith
import org.koin.core.context.loadKoinModules
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The order in which the real [MainActivity] starts things (docs/Plan/17 P6). Koin has started by then, so a model built together with the
 * graph would already have asked for the download here, before either step below.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainActivityModelDownloadTest {
    // Empty: the activity is launched by the test, after its fakes are in Koin.
    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val atInstall = mutableListOf<String>()
    private var preferencesBuilt = false
    private val installer =
        FakeGemmaBaseModelInstaller(
            onInstall = {
                val question = if (AndroidGemmaBaseModelInstaller.confirmationHandler != null) "can ask" else "cannot ask"
                atInstall += "$question, preferences ${if (preferencesBuilt) "built" else "missing"}"
            },
        )
    private lateinit var activity: ActivityScenario<MainActivity>

    @BeforeTest
    fun setUp() {
        AndroidGemmaBaseModelInstaller.confirmationHandler = null
        val dao = FakePayslipDao()
        loadKoinModules(
            listOf(
                testAppModule(),
                modelDownloadModule(),
                payslipStoreModule(),
                correctionModule(),
                historyModule(),
                preferencesTestModule { testPreferences(dao).also { preferencesBuilt = true } },
                module {
                    single<PayslipDao> { dao }
                    single<PdfParser> { FakePdfParser() }
                    single { PayslipRepository(get(), get(), Dispatchers.Unconfined) }
                    single { FinancialIntelligenceRepository(get()) }
                    single { AppSettingsStore(get()) }
                    single<GemmaBaseModelInstaller> { installer }
                },
            ),
        )
        assertEquals(0, installer.installs, "starting Koin must not start the download")
    }

    @AfterTest
    fun tearDown() {
        activity.close()
        AndroidGemmaBaseModelInstaller.confirmationHandler = null
        stopKoin()
    }

    private fun launchActivity() {
        activity = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForIdle()
    }

    /**
     * WHY: the store asks its mobile data question through the handler. Without one, the question never appears and the download waits for
     * Wi-Fi for good. And building the preferences is what applies a stored telemetry opt-out.
     */
    @Test
    fun theDataQuestionAndThePreferencesAreReadyBeforeTheDownloadStarts() {
        launchActivity()

        assertEquals(listOf("can ask, preferences built"), atInstall)
    }

    @Test
    fun aRecreatedActivityAsksForAMissingModelAgain() {
        launchActivity()

        activity.recreate()
        composeRule.waitForIdle()

        assertEquals(2, installer.installs)
    }
}
