package com.payslipmax.pdfparser.di

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.parser.PdfParser
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.telemetry.GemmaInstallTelemetry
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.ui.PayslipViewModel
import com.payslipmax.pdfparser.ui.settings.PreferencesViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.koin.core.Koin
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertNotSame
import kotlin.test.assertSame

/**
 * Koin's side of the settings row and the preferences (docs/Plan/17 P5), on the real app graph. Kept apart from [AppKoinModulesTest] like
 * [RepresentationWiringTest]. That the backup service gets the same store is checked in `shared` (`SettingsStoreWiringTest`).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsWiringTest {
    private lateinit var koin: Koin
    private val built = mutableListOf<PayslipViewModel>()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        // The shared test DAO, because `sharedModule` keeps what it builds for every later test (see GuideKoinTestDao).
        val leaves =
            module {
                single<PayslipDao> { GuideKoinTestDao.dao }
                single<PdfParser> { FakePdfParser() }
            }
        koin = koinApplication { modules(appKoinModules(listOf(leaves))) }.koin
    }

    /** Every collector stops before the test Main goes away. `appModule` keeps its preferences for later tests, so their scope stays usable. */
    @AfterTest
    fun tearDown() {
        (built.map { it.viewModelScope } + koin.get<PreferencesViewModel>().viewModelScope).forEach { it.coroutineContext.cancelChildren() }
        Dispatchers.resetMain()
    }

    private fun payslipViewModel() = koin.get<PayslipViewModel>().also(built::add)

    /** WHY: a new one per screen would load again, in the phone's theme and with the PDF's officer details at first (ScreenOpenedLaterContract). */
    @Test
    fun thePreferencesAreOneLoadedInstanceForEveryScreen() {
        assertSame(koin.get<PreferencesViewModel>(), koin.get<PreferencesViewModel>())
    }

    /** WHY: the opt-out is remembered inside the instance. With one of its own, the model download would go on reporting after an opt-out. */
    @Test
    fun theModelDownloadReportsThroughTheInstanceSettingsSwitchesOff() {
        val telemetry = koin.get<PreferencesViewModel>().installTelemetry
        val (first, recreated) = payslipViewModel() to payslipViewModel()

        assertNotSame(first, recreated, "premise: a recreated activity gets a new view model")
        assertSame(telemetry, first.gemmaInstallTelemetry)
        assertSame(telemetry, recreated.gemmaInstallTelemetry)
        assertSame(telemetry, koin.get<GemmaInstallTelemetry>())
    }

    /** WHY: changes wait for each other only inside one store. With two, a theme change and a PIN reset could undo each other again (bug B6). */
    @Test
    fun everyWriterSharesTheOneSettingsStore() {
        val store = koin.get<AppSettingsStore>()

        assertSame(store, koin.get<PreferencesViewModel>().settingsStore)
        assertSame(store, payslipViewModel().settingsStore)
        assertSame(store, payslipViewModel().settingsStore)
    }
}
