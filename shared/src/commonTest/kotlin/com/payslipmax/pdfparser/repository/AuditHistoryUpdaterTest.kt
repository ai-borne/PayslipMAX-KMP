package com.payslipmax.pdfparser.repository

import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.domain.CorrectionType
import com.payslipmax.pdfparser.domain.EntryCategory
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.domain.SingleCorrection
import com.payslipmax.pdfparser.insights.EngineResult
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.SyntheticMonths
import com.payslipmax.pdfparser.testing.WatchedPayslipsDao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * WHY (docs/Plan/17 P7): Insights and the letters are built from the audit history, so it must follow the stored payslips with the officer's
 * corrections. The payslips are already saved when it runs, so its failure must never fail the save.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AuditHistoryUpdaterTest {
    private val stored = FakePayslipDao()
    private val dao = WatchedPayslipsDao(stored)
    private val repository = PayslipRepository(dao, FakePdfParser(), Dispatchers.Unconfined)
    private val intelligence = CountingAudit(stored)

    private val may2023 = SyntheticMonths.payslip(2023, 5, dsopBalance = 1_100_000.0)
    private val august2024 = SyntheticMonths.payslip(2024, 8, dsopBalance = 2_200_000.0)

    private val raisedBasicPay = SingleCorrection("basicPay", "BPAY", 160_000.0, EntryCategory.EARNING, CorrectionType.EDITED, null, null, 0L)

    private suspend fun save(vararg payslips: ParsedPayslip) = payslips.forEach { stored.insertPayslip(it.toEncryptedEntity()) }

    private suspend fun auditedMonths() = stored.getAllLedgerRecords().first().map { it.dateStr }.sorted()

    private val gate = StoredDataGate()

    private fun TestScope.updater(audit: FinancialIntelligenceRepository = intelligence): AuditHistoryUpdater {
        val scope = CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler))
        return AuditHistoryUpdater(PayslipStore(repository, scope), repository, audit, gate, scope)
    }

    @Test
    fun startupRepairsALedgerThatIsMissingMonthsExactlyOnce() =
        runTest {
            save(may2023, august2024)

            updater()
            assertEquals(listOf("05/2023", "08/2024"), auditedMonths())
            assertEquals(1, intelligence.rebuilds)

            save(SyntheticMonths.payslip(2024, 9, dsopBalance = 2_300_000.0))
            assertEquals(1, intelligence.rebuilds, "a later change of the list must not repeat the startup repair")
        }

    @Test
    fun startupLeavesACompleteLedgerAlone() =
        runTest {
            save(may2023)
            intelligence.rebuildAuditHistory(listOf(may2023))

            updater()

            assertEquals(1, intelligence.rebuilds, "only the one that prepared this test")
        }

    /** WHY: the repair runs once per app start. Spent on a list that is not loaded yet, it would find nothing to repair. */
    @Test
    fun theStartupRepairWaitsForTheLoadedList() =
        runTest {
            save(may2023)
            dao.holdBack()
            updater()
            assertEquals(0, intelligence.rebuilds)

            dao.answer()
            assertEquals(listOf("05/2023"), auditedMonths())
        }

    @Test
    fun anImportedPayslipIsAuditedWithTheOfficersCorrections() =
        runTest {
            save(august2024)
            repository.saveAllCorrections("08/2024", listOf(raisedBasicPay))

            updater().auditImported(august2024)

            assertEquals(160_000.0, stored.getAllLedgerRecords().first().single().basicPay)
        }

    /** WHY (docs/Plan/17 P10): deleted while it was being audited, its figures came back in Pay Audit. */
    @Test
    fun anImportedPayslipThatIsGoneAgainIsNotAudited() =
        runTest {
            updater().auditImported(august2024)

            assertEquals(emptyList(), auditedMonths())
        }

    /** WHY (docs/Plan/17 P10): a repair that ends after a wipe writes the figures of wiped payslips back. */
    @Test
    fun theStartupRepairIsAJobAWipeMustNotMeet() =
        runTest {
            save(may2023)
            var wipe: String? = "not asked"
            val asksDuringTheRepair =
                object : FinancialIntelligenceRepository(stored, Dispatchers.Unconfined) {
                    override suspend fun rebuildAuditHistory(payslips: List<ParsedPayslip>) {
                        wipe = gate.alone { "wiped" }
                    }
                }

            updater(asksDuringTheRepair)

            assertEquals(null, wipe)
        }

    @Test
    fun aRefreshUsesWhatTheDatabaseHoldsNow() =
        runTest {
            save(august2024)
            val updater = updater()
            repository.saveAllCorrections("08/2024", listOf(raisedBasicPay))

            updater.refresh()

            assertEquals(160_000.0, stored.getAllLedgerRecords().first().single().basicPay)
            assertEquals(1, dao.readers, "its own reading ends with it")
        }

    @Test
    fun aFailingAuditNeverFailsTheCaller() =
        runTest {
            save(august2024)
            val updater = updater(FailingAudit(stored, IllegalStateException("audit")))

            updater.refresh()
            updater.auditImported(august2024)
        }

    @Test
    fun aCancelledAuditIsStillACancellation() =
        runTest {
            save(august2024)
            val updater = updater(FailingAudit(stored, CancellationException("closed")))

            assertFailsWith<CancellationException> { updater.refresh() }
            assertFailsWith<CancellationException> { updater.auditImported(august2024) }
        }
}

private class CountingAudit(dao: PayslipDao) : FinancialIntelligenceRepository(dao, Dispatchers.Unconfined) {
    var rebuilds = 0
        private set

    override suspend fun rebuildAuditHistory(payslips: List<ParsedPayslip>) {
        rebuilds++
        super.rebuildAuditHistory(payslips)
    }
}

private class FailingAudit(
    dao: PayslipDao,
    private val failure: Exception,
) : FinancialIntelligenceRepository(dao, Dispatchers.Unconfined) {
    override suspend fun rebuildAuditHistory(payslips: List<ParsedPayslip>): Unit = throw failure

    override suspend fun processPayslipAndRunAnalysis(payslip: ParsedPayslip): EngineResult = throw failure
}
