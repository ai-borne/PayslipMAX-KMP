package com.payslipmax.pdfparser.repository

import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.insights.EngineResult
import com.payslipmax.pdfparser.telemetry.CrashReporter
import com.payslipmax.pdfparser.testing.FakeCrashReporter
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.SyntheticMonths
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** WHY (docs/Plan/17 P7, 14a P10): a `Logger` line also goes to Crashlytics, and a storage message can hold a path or a row. Same set-up as [BackupLogLeakTest]. */
@OptIn(ExperimentalCoroutinesApi::class)
class PayslipStoreLogLeakTest {
    private val reporter = FakeCrashReporter()
    private val dao = FakePayslipDao()
    private val repository = PayslipRepository(dao, FakePdfParser(), Dispatchers.Unconfined)
    private val leaky = IllegalStateException("/data/made/up/payslips.db ABCDE1234F 98765.43")

    @BeforeTest
    fun setUp() {
        stopKoin()
        startKoin { modules(module { single<CrashReporter> { reporter } }) }
    }

    @AfterTest
    fun tearDown() = stopKoin()

    private fun TestScope.scope() = CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler))

    private fun assertOnlyTheseLinesWereSent(vararg lines: String) {
        assertEquals(lines.toList(), reporter.logs)
        assertTrue(reporter.exceptions.isEmpty())
    }

    /** One line for a whole run of failures: it is read again every 30 seconds for as long as it fails. */
    @Test
    fun aReadThatKeepsFailingLogsOneLineWithTheTypeOnly() =
        runTest {
            dao.failGetAllPayslipsWith = leaky

            PayslipStore(repository, scope())
            advanceTimeBy(120_000)

            assertOnlyTheseLinesWereSent("ERROR [PayslipStore] Reading the payslips failed: IllegalStateException")
        }

    @Test
    fun aFailedAuditLogsTheTypeOnly() =
        runTest {
            val broken =
                object : FinancialIntelligenceRepository(dao, Dispatchers.Unconfined) {
                    override suspend fun rebuildAuditHistory(payslips: List<ParsedPayslip>): Unit = throw leaky

                    override suspend fun processPayslipAndRunAnalysis(payslip: ParsedPayslip): EngineResult = throw leaky
                }
            val updater = AuditHistoryUpdater(PayslipStore(repository, scope()), repository, broken, StoredDataGate(), scope())

            updater.refresh()
            val stored = SyntheticMonths.payslip(2024, 8, dsopBalance = 1_100_000.0)
            dao.insertPayslip(stored.toEncryptedEntity())
            updater.auditImported(stored)

            assertOnlyTheseLinesWereSent(
                "ERROR [AuditHistoryUpdater] Audit history refresh failed: IllegalStateException",
                "ERROR [AuditHistoryUpdater] Audit history of an import failed: IllegalStateException",
            )
        }
}
