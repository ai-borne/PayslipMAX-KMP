package com.payslipmax.pdfparser.ui.corrections

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.database.toCorrectionEntity
import com.payslipmax.pdfparser.database.toCorrectionList
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.domain.CorrectionType
import com.payslipmax.pdfparser.domain.EntryCategory
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.domain.SingleCorrection
import com.payslipmax.pdfparser.repository.AuditHistoryUpdater
import com.payslipmax.pdfparser.repository.FinancialIntelligenceRepository
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.repository.PayslipStore
import com.payslipmax.pdfparser.repository.StoredDataGate
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.SyntheticMonths
import com.payslipmax.pdfparser.testing.WatchedCorrectionsDao
import com.payslipmax.pdfparser.testing.WatchedPayslipsDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest

/** The corrections over a fake database that can be slow or broken, with two stored months, May and August 2024 (docs/Plan/17 P8). */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class CorrectionHarness {
    protected val stored = FakePayslipDao()
    protected val payslips = WatchedPayslipsDao(stored)
    protected val dao = WatchedCorrectionsDao(payslips)
    protected val repository = PayslipRepository(dao, FakePdfParser(), Dispatchers.Unconfined)
    protected val gate = StoredDataGate()
    private lateinit var process: CoroutineScope
    protected lateinit var store: PayslipStore
    protected lateinit var corrections: CorrectionSessionViewModel
    protected val state get() = corrections.uiState.value
    protected val session get() = state.session

    @BeforeTest
    fun setUpCorrections() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        runBlocking { listOf(5, 8).forEach { stored.insertPayslip(month(it).toEncryptedEntity()) } }
        process = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        store = PayslipStore(repository, process)
        open()
    }

    @AfterTest
    fun tearDownCorrections() {
        corrections.viewModelScope.cancel()
        process.cancel()
        Dispatchers.resetMain()
    }

    /** Builds the class under test, with an audit of the test's own if it needs one. */
    protected fun open(audit: FinancialIntelligenceRepository = FinancialIntelligenceRepository(dao, Dispatchers.Unconfined)) {
        corrections = CorrectionSessionViewModel(repository, store, AuditHistoryUpdater(store, repository, audit, gate, process), gate)
    }

    protected fun month(
        number: Int,
        basicPay: Double = 150_000.0,
    ): ParsedPayslip = SyntheticMonths.payslip(2024, number, dsopBalance = 1_000_000.0).let { it.copy(earnings = it.earnings.copy(basicPay = basicPay)) }

    protected fun storeCorrections(vararg rows: SingleCorrection) = runBlocking { stored.insertCorrection(rows.toList().toCorrectionEntity(AUGUST)) }

    protected fun storedCorrections(month: String = AUGUST) = runBlocking { stored.getCorrectionByDate(month)?.toCorrectionList() }

    /** The payslip as every screen shows it: the parse with the stored corrections. */
    protected fun shown(month: String = AUGUST) = runBlocking { stored.getPayslipByDate(month) }?.let { store.state.value.payslips.single { it.dateStr == month } }

    protected companion object {
        const val MAY = "05/2024"
        const val AUGUST = "08/2024"
        val BASIC_PAY = SingleCorrection("basicPay", "BPAY", 160_000.0, EntryCategory.EARNING, CorrectionType.EDITED, 150_000.0, "BPAY", 7L)
        val ADDED_EARNING = SingleCorrection("XTRA", "XTRA", 500.0, EntryCategory.EARNING, CorrectionType.ADDED, null, "XTRA", 0L)
        val ADDED_DEDUCTION = SingleCorrection("DEBX", "DEBX", 70.0, EntryCategory.DEDUCTION, CorrectionType.ADDED, null, "DEBX", 0L)

        /** What the old one-field fix left of an added line: an edit of a line the payslip does not have (register item 38). */
        val LOST_LINE = SingleCorrection("LOSTX", "LOSTX", 300.0, EntryCategory.DEDUCTION, CorrectionType.EDITED, null, null, 0L)

        fun tax(amount: Double) = SingleCorrection("incomeTax", "ITAX", amount, EntryCategory.DEDUCTION, CorrectionType.EDITED, 0.0, "ITAX", 0L)
    }
}
