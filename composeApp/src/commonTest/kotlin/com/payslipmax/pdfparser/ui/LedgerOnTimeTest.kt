package com.payslipmax.pdfparser.ui

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.database.LedgerRecordEntity
import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.FinancialIntelligenceRepository
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** WHY (owner, 2027-01-02): History and Insights wait for the ledger so that nothing moves, but it must never keep the payslips from the officer. */
@OptIn(ExperimentalCoroutinesApi::class)
class LedgerOnTimeTest {
    private val fake = FakePayslipDao()
    private var reading: suspend () -> Unit = {}
    private val dao =
        object : PayslipDao by fake {
            override fun getAllLedgerRecords(): Flow<List<LedgerRecordEntity>> =
                flow {
                    reading()
                    emitAll(fake.getAllLedgerRecords())
                }
        }
    private val main = UnconfinedTestDispatcher()
    private val viewModel by lazy {
        val noAudit =
            object : FinancialIntelligenceRepository(dao, Dispatchers.Unconfined) {
                override suspend fun rebuildAuditHistory(payslips: List<ParsedPayslip>) = Unit
            }
        testPayslipViewModel(PayslipRepository(dao, FakePdfParser(), Dispatchers.Unconfined), AppSettingsStore(dao), noAudit)
    }
    private val ledger get() = viewModel.ledgerRecords.value

    @BeforeTest
    fun setUp() = Dispatchers.setMain(main)

    @AfterTest
    fun tearDown() {
        viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    private fun aScreenReads(steps: suspend TestScope.() -> Unit) =
        runTest(main) {
            fake.insertLedgerRecord(ROW)
            backgroundScope.launch { viewModel.ledgerRecords.collect {} }
            steps()
        }

    @Test
    fun aLedgerThatIsReadIsGivenAtOnceAndStays() =
        aScreenReads {
            assertEquals(listOf(ROW), ledger)
            advanceTimeBy(60_000)
            assertEquals(listOf(ROW), ledger, "the time limit must not take it away")
        }

    /** WHY: an answer of the time limit that comes after the ledger could put an older ledger back on screen. */
    @Test
    fun onceTheLedgerIsReadTheTimeLimitSaysNothingMore() =
        runTest(main) {
            val answers = mutableListOf<List<LedgerRecordEntity>>()
            val ledgerThatIsFollowed = MutableStateFlow(listOf(ROW))
            backgroundScope.launch { ledgerThatIsFollowed.neverLate(otherwise = { emptyList() }).collect { answers += it } }

            advanceTimeBy(60_000)

            assertEquals(listOf(listOf(ROW)), answers.toList())
        }

    @Test
    fun anEmptyLedgerIsAnAnswer() =
        runTest(main) {
            backgroundScope.launch { viewModel.ledgerRecords.collect {} }
            assertEquals(emptyList(), ledger)
        }

    @Test
    fun aLedgerThatNeverAnswersIsGivenUpAfterAShortWait() {
        reading = { awaitCancellation() }
        aScreenReads {
            assertNull(ledger, "not read yet")
            advanceTimeBy(LEDGER_WAIT.inWholeMilliseconds + 1)
            assertEquals(emptyList(), ledger)
        }
    }

    @Test
    fun aLedgerThatComesAfterTheWaitIsStillShown() {
        val answer = CompletableDeferred<Unit>()
        reading = { answer.await() }
        aScreenReads {
            advanceTimeBy(60_000)
            answer.complete(Unit)
            assertEquals(listOf(ROW), ledger)
        }
    }

    @Test
    fun aLedgerThatCannotBeReadIsAnEmptyOne() {
        reading = { throw IllegalStateException("made up") }
        aScreenReads { assertEquals(emptyList(), ledger) }
    }

    /** WHY: the ledger is read again when the officer comes back to the tab. What is on screen must not vanish because that reading goes wrong. */
    @Test
    fun aLaterReadingThatFailsOrHangsKeepsTheLedgerThatWasRead() =
        runTest(main) {
            fake.insertLedgerRecord(ROW)
            listOf<suspend () -> Unit>({}, { throw IllegalStateException("made up") }, { awaitCancellation() }).forEach { next ->
                reading = next
                val visit = launch { viewModel.ledgerRecords.collect {} }
                advanceTimeBy(60_000)
                assertEquals(listOf(ROW), ledger)
                visit.cancel()
                advanceTimeBy(UI_STOP_TIMEOUT_MS + 1)
            }
        }

    private companion object {
        val ROW =
            LedgerRecordEntity(
                dateStr = "08/2024", year = 2024, monthNum = 8, basicPay = 0.0, dearnessAllowance = 0.0, militaryServicePay = 0.0, transportAllowance = 0.0,
                transportAllowanceDa = 0.0, houseRentAllowance = 0.0, grossPay = 0.0, dsopSubscription = 0.0, incomeTax = 0.0, netPay = 0.0,
            )
    }
}
