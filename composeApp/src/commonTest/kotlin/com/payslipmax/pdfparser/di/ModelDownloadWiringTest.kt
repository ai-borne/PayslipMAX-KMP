package com.payslipmax.pdfparser.di

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.insights.gemma.GemmaBaseModelInstaller
import com.payslipmax.pdfparser.insights.gemma.GemmaModelStorageManager
import com.payslipmax.pdfparser.parser.PdfParser
import com.payslipmax.pdfparser.telemetry.GemmaInstallTelemetry
import com.payslipmax.pdfparser.testing.FakeGemmaBaseModelInstaller
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.ui.modeldownload.ModelDownloadViewModel
import com.payslipmax.pdfparser.ui.settings.PreferencesViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame

/** Koin's side of the AI model download (docs/Plan/17 P6), on the real app graph and, in `iosSimulatorArm64Test`, with the iPhone's installer. */
@OptIn(ExperimentalCoroutinesApi::class)
class ModelDownloadWiringTest {
    // The shared test DAO, because `sharedModule` keeps what it builds for every later test (see GuideKoinTestDao). The two module functions
    // again, because `appModule` keeps the singles of its own copies.
    private val leaves =
        module {
            single<PayslipDao> { GuideKoinTestDao.dao }
            single<PdfParser> { FakePdfParser() }
        }
    private val koin = koinApplication { modules(appKoinModules(listOf(leaves, settingsModule(), modelDownloadModule()))) }.koin

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // Cancelled and waited for, as in AppKoinModulesTest: a collector still stopping when the test Main goes away fails whichever test is next.
    @AfterTest
    fun tearDown() {
        val scopes = listOf(koin.get<ModelDownloadViewModel>().viewModelScope, koin.get<PreferencesViewModel>().viewModelScope)
        runBlocking { scopes.forEach { it.coroutineContext.job.cancelAndJoin() } }
        Dispatchers.resetMain()
    }

    /**
     * Moved from GemmaInstallerDiWiringTest with its name. WHY: the iOS installer's reporters are process-wide statics that each new installer
     * overwrites, so a second one would silently cut off the first one's listener. And two view models would each report the same install.
     */
    @Test
    fun everyViewModelInstanceSharesOneGemmaInstaller() {
        val model = koin.get<ModelDownloadViewModel>()

        assertSame(model, koin.get<ModelDownloadViewModel>(), "a recreated activity must get the model that is already listening")
        assertSame(koin.get<GemmaBaseModelInstaller>(), model.installer)
        assertSame(koin.get<GemmaBaseModelInstaller>(), koin.get<GemmaBaseModelInstaller>())
    }

    /** Moved from SettingsWiringTest with its name. WHY: the opt-out is remembered inside the instance, so a second one would go on reporting. */
    @Test
    fun theModelDownloadReportsThroughTheInstanceSettingsSwitchesOff() {
        val telemetry = koin.get<PreferencesViewModel>().installTelemetry

        assertSame(telemetry, koin.get<ModelDownloadViewModel>().installTelemetry)
        assertSame(telemetry, koin.get<GemmaInstallTelemetry>())
    }

    /**
     * WHY: on Android the mobile data question needs MainActivity's handler, which does not exist yet when Koin starts. Building the model is
     * seen here by the installer it asks for.
     */
    @Test
    fun startingKoinDoesNotBuildTheModelDownload() {
        var built = false
        val fakeStore =
            module {
                single<GemmaBaseModelInstaller> {
                    built = true
                    FakeGemmaBaseModelInstaller()
                }
            }

        koinApplication { modules(appKoinModules(listOf(modelDownloadModule(), fakeStore))) }

        assertFalse(built)
    }

    /** It remembers nothing, so there is no reason to keep one for the life of the app. */
    @Test
    fun theModelFileCheckIsNotShared() {
        assertNotSame(koin.get<GemmaModelStorageManager>(), koin.get<GemmaModelStorageManager>())
    }
}
