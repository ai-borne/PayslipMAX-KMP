package com.payslipmax.pdfparser

import android.os.Looper
import com.payslipmax.pdfparser.database.PayslipDao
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
import org.junit.runner.RunWith
import org.koin.core.context.loadKoinModules
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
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
    private val atInstall = mutableListOf<String>()
    private var preferencesBuilt = false
    private val installer =
        FakeGemmaBaseModelInstaller(
            onInstall = {
                val question = if (AndroidGemmaBaseModelInstaller.confirmationHandler != null) "can ask" else "cannot ask"
                atInstall += "$question, preferences ${if (preferencesBuilt) "built" else "missing"}"
            },
        )
    private lateinit var activity: ActivityController<MainActivity>

    @BeforeTest
    fun setUp() {
        AndroidGemmaBaseModelInstaller.confirmationHandler = null
        val dao = FakePayslipDao()
        loadKoinModules(
            listOf(
                testAppModule(),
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
        activity = Robolectric.buildActivity(MainActivity::class.java)
    }

    @AfterTest
    fun tearDown() {
        activity.close()
        AndroidGemmaBaseModelInstaller.confirmationHandler = null
        stopKoin()
    }

    private fun settle() = shadowOf(Looper.getMainLooper()).idle()

    /**
     * WHY: the store asks its mobile data question through the handler. Without one, the question never appears and the download waits for
     * Wi-Fi for good. And building the preferences is what applies a stored telemetry opt-out.
     */
    @Test
    fun theDataQuestionAndThePreferencesAreReadyBeforeTheDownloadStarts() {
        activity.setup()
        settle()

        assertEquals(listOf("can ask, preferences built"), atInstall)
    }

    @Test
    fun aRecreatedActivityAsksForAMissingModelAgain() {
        activity.setup()
        settle()

        activity.recreate()
        settle()

        assertEquals(2, installer.installs)
    }
}
