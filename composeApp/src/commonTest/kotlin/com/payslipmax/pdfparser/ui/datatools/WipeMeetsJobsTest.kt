package com.payslipmax.pdfparser.ui.datatools

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.crypto.CryptoHelper
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.database.PayslipPdfEntity
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.domain.CorrectionType
import com.payslipmax.pdfparser.domain.EntryCategory
import com.payslipmax.pdfparser.domain.SingleCorrection
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.FinancialIntelligenceRepository
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.repository.WipeResult
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.HeldPdfParser
import com.payslipmax.pdfparser.testing.SyntheticMonths
import com.payslipmax.pdfparser.testing.WatchedCorrectionsDao
import com.payslipmax.pdfparser.ui.PayslipViewModel
import com.payslipmax.pdfparser.ui.corrections.testCorrections
import com.payslipmax.pdfparser.ui.onFilePicked
import com.payslipmax.pdfparser.ui.resetPinWithPdf
import com.payslipmax.pdfparser.ui.testPayslipViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * WHY (docs/Plan/17 P10): each of these jobs writes payslip data when it ends. Wiped in between, the payslips came back although the officer had
 * been told they were gone. A wipe is refused while one runs, so nothing is half deleted, and works once it has ended. Backups are in
 * `BackupMeetsWipeTest`, orders in `BankWipeTest`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class WipeMeetsJobsTest {
    private val stored = FakePayslipDao()
    private val dao = WatchedCorrectionsDao(stored)
    private val parser = HeldPdfParser()
    private val repository = PayslipRepository(dao, parser, Dispatchers.Unconfined)
    private val settings = AppSettingsStore(dao)
    private val tools = TestDataTools(repository, settings)
    private lateinit var viewModel: PayslipViewModel

    private val july = SyntheticMonths.payslip(2024, 7, dsopBalance = 1_000_000.0, pan = PAN)
    private val august = SyntheticMonths.payslip(2024, 8, dsopBalance = 1_100_000.0, pan = PAN)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() {
        viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    private suspend fun rows() = stored.getAllPayslips().first().map { it.dateStr } + stored.getAllPdfs().map { it.dateStr } + stored.getAllLedgerRecords().first().map { it.dateStr }

    private fun lastResult() = (tools.wipe.state.value as? WipeUiState.Ended)?.result

    /** [start] begins the job, which then waits; [finish] lets it end. */
    private fun aWipeIsRefusedDuring(
        start: () -> Unit,
        finish: () -> Unit = parser::release,
    ) = runTest {
        stored.insertPayslip(july.toEncryptedEntity())
        stored.insertPayslipPdf(PayslipPdfEntity(july.dateStr, PDF))
        stored.insertSettings(AppSettingsEntity(isLockEnabled = true, appPinHash = CryptoHelper.sha256("2580")))
        parser.parser.result = Result.success(august)
        parser.parser.resultsByFilename = mapOf("07/2024.pdf" to Result.success(july))
        viewModel = testPayslipViewModel(repository, settings, FinancialIntelligenceRepository(dao, Dispatchers.Unconfined), dataTools = tools)
        val before = rows()
        start()

        tools.wipe.wipe()
        assertEquals(WipeResult.BUSY, lastResult())
        assertEquals(before, rows(), "nothing was deleted")
        finish()

        tools.wipe.wipe()
        assertEquals(WipeResult.DONE, lastResult(), "the job has left the gate")
        assertEquals(emptyList(), rows())
    }

    @Test
    fun anImportFromTheUploadDialog() = aWipeIsRefusedDuring({ viewModel.onFilePicked(PDF, "payslip.pdf") })

    @Test
    fun anImportWithAPassword() = aWipeIsRefusedDuring({ viewModel.importPayslip(PDF, "pw", "payslip.pdf") })

    @Test
    fun aReparse() = aWipeIsRefusedDuring({ tools.reparse(viewModel).reparse("pw") })

    @Test
    fun aCorrectionBeingSaved() =
        aWipeIsRefusedDuring(
            start = {
                dao.holdWriting()
                viewModel.testCorrections(tools.gate).fixOneField("07/2024", SingleCorrection("basicPay", "BPAY", 160_000.0, EntryCategory.EARNING, CorrectionType.EDITED, null, null, 0L))
            },
            finish = dao::answerWriting,
        )

    /** It stores the payslip that proved the PIN's owner, and the PIN's own row. */
    @Test
    fun aPinReset() = aWipeIsRefusedDuring({ viewModel.resetPinWithPdf(PDF, "pw") {} })

    private companion object {
        const val PAN = "MADEUPPAN1"
        val PDF = byteArrayOf(0x25, 0x50, 0x44, 0x46)
    }
}
