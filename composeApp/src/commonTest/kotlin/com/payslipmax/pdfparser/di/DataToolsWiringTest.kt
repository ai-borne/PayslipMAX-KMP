package com.payslipmax.pdfparser.di

import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.parser.PdfParser
import com.payslipmax.pdfparser.repository.DataWiper
import com.payslipmax.pdfparser.repository.LetterShare
import com.payslipmax.pdfparser.repository.OpenedPdfCopies
import com.payslipmax.pdfparser.repository.PrivateCopies
import com.payslipmax.pdfparser.repository.StoredDataGate
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.ui.datatools.ReparseViewModel
import com.payslipmax.pdfparser.ui.datatools.SampleDataViewModel
import com.payslipmax.pdfparser.ui.datatools.WipeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertSame

/**
 * WHY (docs/Plan/17 P10): with a second gate a wipe would not know of a running job, with a second wiper the screens would not hear of it, and with a
 * second view model the next Settings screen would show a running job as not started.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DataToolsWiringTest {
    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun eachOfTheseIsOneForTheWholeApp() {
        val leaves =
            module {
                single<PayslipDao> { GuideKoinTestDao.dao }
                single<PdfParser> { FakePdfParser() }
            }
        val koin = koinApplication { modules(appKoinModules(listOf(leaves))) }.koin

        assertSame(koin.get<StoredDataGate>(), koin.get<StoredDataGate>())
        assertSame(koin.get<DataWiper>(), koin.get<DataWiper>())
        assertSame(koin.get<PrivateCopies>(), koin.get<PrivateCopies>())
        assertSame(koin.get<OpenedPdfCopies>(), koin.get<OpenedPdfCopies>())
        assertSame(koin.get<LetterShare>(), koin.get<LetterShare>())
        assertSame(koin.get<ReparseViewModel>(), koin.get<ReparseViewModel>())
        assertSame(koin.get<WipeViewModel>(), koin.get<WipeViewModel>())
        assertSame(koin.get<SampleDataViewModel>(), koin.get<SampleDataViewModel>())
    }
}
