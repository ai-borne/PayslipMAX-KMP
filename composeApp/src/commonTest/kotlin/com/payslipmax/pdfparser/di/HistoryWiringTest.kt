package com.payslipmax.pdfparser.di

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.parser.PdfParser
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.ui.history.HistoryViewModel
import kotlinx.coroutines.CoroutineScope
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
import kotlin.test.assertEquals

/** Koin's side of what is open in History (docs/Plan/17 P9), on the app graph that both platforms start. */
@OptIn(ExperimentalCoroutinesApi::class)
class HistoryWiringTest {
    private val leaves =
        module {
            single<PayslipDao> { FakePayslipDao() }
            single<PdfParser> { FakePdfParser() }
        }

    // `appModule` brings its own historyModule(); this only replaces the payslip store's singles, which it keeps from an earlier test.
    private val koin = koinApplication { modules(appKoinModules(listOf(leaves, payslipStoreModule()))) }.koin

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() {
        val scopes = listOf(koin.get<HistoryViewModel>().viewModelScope, koin.get<CoroutineScope>(payslipStoreScope))
        runBlocking { scopes.forEach { it.coroutineContext.job.cancelAndJoin() } }
        koin.close()
        Dispatchers.resetMain()
    }

    /**
     * WHY: a dark-mode switch builds the app's screens anew, and on the iPhone the payslip page is a screen of its own. With one instance per request
     * the years would be forgotten, and the page would not know which payslip History opened and would close itself.
     */
    @Test
    fun whatIsOpenInHistoryIsOneInstanceSoARebuiltAppAndThePayslipPageFindIt() {
        koin.get<HistoryViewModel>().openPayslip("08/2024")

        assertEquals("08/2024", koin.get<HistoryViewModel>().uiState.value.openedPayslip)
    }
}
