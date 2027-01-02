package com.payslipmax.pdfparser.ui.datatools

import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.AuditHistoryUpdater
import com.payslipmax.pdfparser.repository.DataWiper
import com.payslipmax.pdfparser.repository.FinancialIntelligenceRepository
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.repository.PayslipStore
import com.payslipmax.pdfparser.repository.PrivateCopies
import com.payslipmax.pdfparser.repository.StoredDataGate
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.ui.PayslipViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.koin.core.module.Module
import org.koin.dsl.module

/** Wipe, re-parse and sample payslips over a test's own database, sharing one gate as in the app (docs/Plan/17 P10). */
class TestDataTools(
    private val repository: PayslipRepository,
    settingsStore: AppSettingsStore,
    /** A test whose database is slow passes its own, or the wait would be real time. */
    dispatcher: CoroutineDispatcher = Dispatchers.Unconfined,
) {
    val gate = StoredDataGate()
    val wiper = DataWiper(repository, settingsStore, PrivateCopies(emptyList()), gate, database = {}, dispatcher = dispatcher)
    val wipe by lazy { WipeViewModel(wiper) }
    val sampleData by lazy { SampleDataViewModel(repository, gate) }

    fun reparse(viewModel: PayslipViewModel) = ReparseViewModel(repository, viewModel.auditHistory, gate)

    /** With an audit of its own, for a test that needs no other part of the app. */
    fun reparse(
        audit: FinancialIntelligenceRepository = FinancialIntelligenceRepository(FakePayslipDao(), Dispatchers.Unconfined),
        process: CoroutineScope = CoroutineScope(Dispatchers.Unconfined),
    ) = ReparseViewModel(repository, AuditHistoryUpdater(PayslipStore(repository, process), repository, audit, gate, process), gate)
}

/**
 * What `App` and the Settings screen take from Koin for these jobs, for a test that only draws them: over an empty database of its own, built when
 * first asked for. Bindings and not a module to include, because Koin loads an included module last and would replace a test's own.
 */
fun Module.dataToolsTestBindings() {
    val tools by lazy {
        val dao = FakePayslipDao()
        TestDataTools(PayslipRepository(dao, FakePdfParser(), Dispatchers.Unconfined), AppSettingsStore(dao))
    }
    single { tools.gate }
    single { tools.wiper }
    single { tools.wipe }
    single { tools.sampleData }
    single { tools.reparse() }
}

fun dataToolsTestModule(): Module = module { dataToolsTestBindings() }
