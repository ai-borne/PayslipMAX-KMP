package com.payslipmax.pdfparser.ui

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.database.PayslipPdfEntity
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.insights.WealthOptimizationEngine
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.FinancialIntelligenceRepository
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.SyntheticLetters
import com.payslipmax.pdfparser.testing.SyntheticMonths
import com.payslipmax.pdfparser.ui.datatools.TestDataTools
import com.payslipmax.pdfparser.ui.history.HistoryViewModel
import com.payslipmax.pdfparser.ui.history.testHistory
import com.payslipmax.pdfparser.ui.representation.RepresentationViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * WHY (docs/Plan/17 P10): a wipe, a re-parse and the import after them each change what is stored. Everyone who reads it must follow: the chosen
 * month and its tax, History's open years, the ledger behind Insights and Pay Audit, and the letters.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DataJobsReachEveryReaderTest {
    private val dao = FakePayslipDao()
    private val parser = FakePdfParser()
    private val repository = PayslipRepository(dao, parser, Dispatchers.Unconfined)
    private val intelligence = FinancialIntelligenceRepository(dao, Dispatchers.Unconfined)
    private val tools = TestDataTools(repository, AppSettingsStore(dao))
    private val next = SyntheticMonths.payslip(2024, 8, dsopBalance = 2_200_000.0)
    private lateinit var viewModel: PayslipViewModel
    private lateinit var history: HistoryViewModel
    private lateinit var letters: RepresentationViewModel

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() {
        letters.viewModelScope.cancel()
        viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    /** The app over six months and the one letter they give, with the ledger and the letters on screen. */
    private suspend fun TestScope.startApp() {
        SyntheticLetters.months.forEach {
            dao.insertPayslip(it.toEncryptedEntity())
            dao.insertPayslipPdf(PayslipPdfEntity(it.dateStr, PDF))
        }
        intelligence.rebuildAuditHistory(SyntheticLetters.months)
        viewModel = testPayslipViewModel(repository, AppSettingsStore(dao), intelligence, dataTools = tools)
        history = viewModel.testHistory()
        letters = RepresentationViewModel(intelligence, tools.wiper.wipes)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.ledgerRecords.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { letters.drafts.collect {} }
        assertEquals(listOf(SyntheticLetters.LETTER_MONTH), letters.drafts.value.map { it.disputeMonth }, "premise: the months give one letter")
    }

    private fun wipe() = tools.wipe.wipe()

    private fun reparse() = tools.reparse(viewModel).reparse("pw")

    private fun import(payslip: ParsedPayslip) {
        parser.result = Result.success(payslip)
        viewModel.onFilePicked(PDF, "payslip.pdf")
    }

    private fun assertEveryoneShows(
        months: List<ParsedPayslip>,
        chosen: ParsedPayslip,
        openYears: Set<Int> = setOf(chosen.year),
    ) {
        assertEquals(months, viewModel.shownList)
        assertEquals(chosen, viewModel.shownMonth)
        assertEquals(WealthOptimizationEngine.analyzeLedger(months, chosen), viewModel.shownTax)
        assertEquals(months.map { it.dateStr }, viewModel.ledgerRecords.value?.map { it.dateStr })
        assertEquals(openYears, history.uiState.value.openYears)
    }

    @Test
    fun afterAWipeNobodyHasAnythingAndTheNextImportStartsAfresh() =
        runTest {
            startApp()

            wipe()

            assertTrue(viewModel.storedPayslips.value.isLoaded && viewModel.shownList.isEmpty())
            assertNull(viewModel.shownMonth)
            assertNull(viewModel.shownTax)
            assertEquals(emptyList(), viewModel.ledgerRecords.value)
            assertEquals(emptyMap(), history.uiState.value.years)
            assertEquals(emptyList(), letters.drafts.value)

            import(next)

            assertEveryoneShows(listOf(next), chosen = next)
            assertEquals(emptyList(), letters.drafts.value)
        }

    @Test
    fun afterAReparseEveryoneHasTheNewFiguresAndALetterThatNoLongerHoldsIsGone() =
        runTest {
            startApp()
            val fixed = SyntheticLetters.months.map { if (it.dateStr == SyntheticLetters.LETTER_MONTH) SyntheticLetters.marchAsPaid else it }
            parser.resultsByFilename = fixed.associate { "${it.dateStr}.pdf" to Result.success(it) }

            reparse()

            assertEveryoneShows(fixed, chosen = fixed.last())
            val march = viewModel.ledgerRecords.value?.single { it.dateStr == SyntheticLetters.LETTER_MONTH }
            assertEquals(SyntheticLetters.marchAsPaid.earnings.transportAllowance, march?.transportAllowance)
            assertEquals(emptyList(), letters.drafts.value)

            import(next)

            assertEveryoneShows(fixed + next, chosen = next, openYears = setOf(2018, 2024))
        }

    private companion object {
        val PDF = byteArrayOf(0x25, 0x50, 0x44, 0x46)
    }
}
