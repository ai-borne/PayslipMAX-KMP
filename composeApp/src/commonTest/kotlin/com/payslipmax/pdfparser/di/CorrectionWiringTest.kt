package com.payslipmax.pdfparser.di

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.parser.PdfParser
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.ui.corrections.CorrectionSessionViewModel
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
import kotlin.test.assertSame

/** Koin's side of the corrections (docs/Plan/17 P8), on the app graph that both platforms start. */
@OptIn(ExperimentalCoroutinesApi::class)
class CorrectionWiringTest {
    private val leaves =
        module {
            single<PayslipDao> { FakePayslipDao() }
            single<PdfParser> { FakePdfParser() }
        }

    // `appModule` brings its own correctionModule(); this only replaces the payslip store's singles, which it keeps from an earlier test.
    private val koin = koinApplication { modules(appKoinModules(listOf(leaves, payslipStoreModule()))) }.koin

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() {
        val scopes = listOf(koin.get<CorrectionSessionViewModel>().viewModelScope, koin.get<CoroutineScope>(payslipStoreScope))
        runBlocking { scopes.forEach { it.coroutineContext.job.cancelAndJoin() } }
        koin.close()
        Dispatchers.resetMain()
    }

    /**
     * WHY: Android builds the payslip page anew on a dark-mode switch and the iPhone's swipe guard asks from outside it. With one instance per
     * request, the edits would be gone after the switch and a swipe would throw them away.
     */
    @Test
    fun theCorrectionsAreOneInstanceSoARebuiltPageAndTheSwipeGuardSeeTheSameEdits() {
        assertSame(koin.get<CorrectionSessionViewModel>(), koin.get<CorrectionSessionViewModel>())
    }
}
