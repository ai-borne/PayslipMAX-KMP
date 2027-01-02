package com.payslipmax.pdfparser.ui.datatools

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.database.PayslipPdfEntity
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.parser.PdfParser
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.FinancialIntelligenceRepository
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.repository.ReparseSummary
import com.payslipmax.pdfparser.telemetry.CrashReporter
import com.payslipmax.pdfparser.testing.FakeCrashReporter
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.HeldPdfParser
import com.payslipmax.pdfparser.testing.SyntheticMonths
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** WHY (docs/Plan/17 P10): the dialog used to hold the running state and the result, so a dark-mode switch lost both, and a failure reached it as raw text. */
@OptIn(ExperimentalCoroutinesApi::class)
class ReparseViewModelTest {
    private val reporter = FakeCrashReporter()
    private val dao = FakePayslipDao()
    private val parser = HeldPdfParser()
    private val process = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val intelligence = FinancialIntelligenceRepository(dao, Dispatchers.Unconfined)
    private lateinit var model: ReparseViewModel

    private val july = SyntheticMonths.payslip(2024, 7, dsopBalance = 1_000_000.0)
    private val august = SyntheticMonths.payslip(2024, 8, dsopBalance = 1_100_000.0)

    private fun ParsedPayslip.paid(basicPay: Double) = copy(earnings = earnings.copy(basicPay = basicPay))

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        stopKoin()
        startKoin { modules(module { single<CrashReporter> { reporter } }) }
    }

    @AfterTest
    fun tearDown() {
        model.viewModelScope.cancel()
        process.cancel()
        stopKoin()
        Dispatchers.resetMain()
    }

    private suspend fun start(pdfs: PdfParser = parser) {
        listOf(july, august).forEach {
            dao.insertPayslip(it.toEncryptedEntity())
            dao.insertPayslipPdf(PayslipPdfEntity(it.dateStr, byteArrayOf(1)))
            intelligence.processPayslipAndRunAnalysis(it)
        }
        model = TestDataTools(PayslipRepository(dao, pdfs, Dispatchers.Unconfined), AppSettingsStore(dao)).reparse(intelligence, process)
    }

    private fun reads(vararg results: Pair<ParsedPayslip, Result<ParsedPayslip>>) {
        parser.parser.resultsByFilename = results.associate { (payslip, result) -> "${payslip.dateStr}.pdf" to result }
    }

    @Test
    fun theResultWaitsUntilItIsPutAway() =
        runTest {
            start()
            reads(july to Result.success(july), august to Result.failure(Exception("made up")))
            assertEquals(ReparseUiState.Idle, model.state.value)

            model.reparse(PASSWORD)
            assertEquals(ReparseUiState.Running, model.state.value)
            model.dismiss()
            assertEquals(ReparseUiState.Running, model.state.value, "a running job cannot be put away")
            parser.release()

            assertEquals(ReparseUiState.Done(ReparseSummary(total = 2, succeeded = 1, failedDates = listOf("08/2024"))), model.state.value)
            model.dismiss()
            assertEquals(ReparseUiState.Idle, model.state.value)
        }

    @Test
    fun aSecondPressWhileItRunsIsIgnored() =
        runTest {
            start()
            reads(july to Result.success(july), august to Result.success(august))

            model.reparse(PASSWORD)
            model.reparse("another")
            parser.release()

            assertEquals(listOf(PASSWORD, PASSWORD), parser.passwords, "each PDF once, with the first password")
        }

    /** WHY: the parser fix must reach Pay Audit, not only the payslip list. */
    @Test
    fun theLedgerFollowsTheNewParse() =
        runTest {
            start()
            reads(july to Result.success(july.paid(9_999.0)), august to Result.success(august))

            model.reparse(PASSWORD)
            parser.release()

            assertEquals(9_999.0, dao.getLedgerRecordByDate("07/2024")?.basicPay)
        }

    /** WHY: July was stored before August broke the run, and Pay Audit went on judging its old figures until the next start. */
    @Test
    fun aRunThatBreaksHalfWayFailsWithAFixedStateAndLeavesTheLedgerRight() =
        runTest {
            val breaksAtAugust =
                object : PdfParser by parser {
                    override suspend fun decryptAndParse(
                        pdfBytes: ByteArray,
                        password: String,
                        filename: String,
                    ): Result<ParsedPayslip> = if ("07" in filename) Result.success(july.paid(9_999.0)) else throw IllegalStateException(LEAKY)
                }
            start(breaksAtAugust)

            model.reparse(PASSWORD)

            assertEquals(ReparseUiState.Failed, model.state.value)
            assertEquals(9_999.0, dao.getLedgerRecordByDate("07/2024")?.basicPay)
            assertEquals(listOf("07/2024", "08/2024"), dao.getAllPayslips().first().map { it.dateStr }, "nothing is lost")
            assertEquals(listOf("ERROR [ReparseViewModel] Re-parsing failed: IllegalStateException"), reporter.logs)
        }

    @Test
    fun thePasswordIsInNoState() =
        runTest {
            start()
            reads(july to Result.failure(Exception(PASSWORD)), august to Result.failure(Exception(PASSWORD)))

            model.reparse(PASSWORD)
            assertFalse(PASSWORD in model.state.value.toString())
            parser.release()

            assertTrue(model.state.value is ReparseUiState.Done)
            assertFalse(PASSWORD in model.state.value.toString())
            assertTrue(reporter.logs.none { PASSWORD in it })
        }

    private companion object {
        const val PASSWORD = "Made#Up-1"
        const val LEAKY = "/data/made/up/payslips.db ABCDE1234F 98765.43"
    }
}
