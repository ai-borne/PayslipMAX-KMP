package com.payslipmax.pdfparser.repository

import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.SyntheticMonths
import com.payslipmax.pdfparser.testing.WatchedPayslipsDao
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** WHY (docs/Plan/17 P7): the whole app shows one list and one month, so every rule about which month that is lives, and is tested, here. */
@OptIn(ExperimentalCoroutinesApi::class)
class PayslipStoreTest {
    private val stored = FakePayslipDao()
    private val dao = WatchedPayslipsDao(stored)

    private val may2023 = SyntheticMonths.payslip(2023, 5, dsopBalance = 1_100_000.0)
    private val november2023 = SyntheticMonths.payslip(2023, 11, dsopBalance = 1_500_000.0)
    private val august2024 = SyntheticMonths.payslip(2024, 8, dsopBalance = 2_200_000.0)

    private suspend fun save(vararg payslips: ParsedPayslip) = payslips.forEach { stored.insertPayslip(it.toEncryptedEntity()) }

    private fun TestScope.store(from: PayslipDao = dao): PayslipStore {
        val scope = CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler))
        return PayslipStore(PayslipRepository(from, FakePdfParser(), Dispatchers.Unconfined), scope)
    }

    private val PayslipStore.month get() = state.value.selected?.dateStr

    @Test
    fun untilTheDatabaseAnswersTheListIsNotLoadedRatherThanEmpty() =
        runTest {
            dao.holdBack()
            val store = store()
            assertFalse(store.state.value.isLoaded)

            dao.answer()
            assertTrue(store.state.value.isLoaded)
            assertTrue(store.state.value.payslips.isEmpty())
            assertNull(store.month)
        }

    @Test
    fun whoAsksForTheLoadedListWaitsForItAndNeverGetsAnUnloadedOne() =
        runTest {
            save(august2024)
            dao.holdBack()
            val store = store()
            val answers = mutableListOf<Int>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { answers += store.loadedPayslips.first().size }
            assertTrue(answers.isEmpty())

            dao.answer()
            assertEquals(listOf(1), answers)
        }

    @Test
    fun theLatestMonthIsTheLastInTheDatabasesOrder() =
        runTest {
            save(august2024, may2023)

            assertEquals("08/2024", store().month)
        }

    @Test
    fun theChosenMonthShowsWhatIsStoredNowNotWhatWasChosen() =
        runTest {
            save(may2023, august2024)
            val store = store()
            store.select("05/2023")

            save(may2023.copy(monthName = "Changed"))

            assertEquals("Changed", store.state.value.selected?.monthName)
        }

    @Test
    fun choosingAMonthThatIsNotStoredChangesNothing() =
        runTest {
            save(may2023, august2024)
            val store = store()
            store.select("05/2023")

            store.select("01/1999")

            assertEquals("05/2023", store.month)
        }

    @Test
    fun aChosenMonthThatIsGoneIsReplacedByTheLatest() =
        runTest {
            save(may2023, november2023, august2024)
            val store = store()
            store.select("11/2023")

            stored.deletePayslip("11/2023")

            assertEquals("08/2024", store.month)
        }

    /** The database may answer with the list from before the import once more. The screen then stays where it was, never on the latest month. */
    @Test
    fun anImportedMonthIsShownOnlyOnceItIsInTheListAndUntilThenThePreviousOneStays() =
        runTest {
            save(may2023, august2024)
            val store = store()
            store.select("05/2023")

            store.showImported("11/2023")
            assertEquals("05/2023", store.month)
            save(may2023.copy(monthName = "An older answer"))
            assertEquals("05/2023", store.month)

            save(november2023)
            assertEquals("11/2023", store.month)
        }

    @Test
    fun anImportedMonthThatIsAlreadyInTheListIsShownAtOnce() =
        runTest {
            save(may2023, august2024)
            val store = store()

            store.showImported("05/2023")

            assertEquals("05/2023", store.month)
        }

    @Test
    fun aMonthTheOfficerChoosesMeanwhileIsNotTakenAwayByALateImport() =
        runTest {
            save(may2023, august2024)
            val store = store()
            store.showImported("11/2023")

            store.select("05/2023")
            save(november2023)

            assertEquals("05/2023", store.month)
        }

    /** WHY: "delete all data" must leave nothing behind, so a month awaited before it must not steer what is shown after it. */
    @Test
    fun anEmptyListForgetsTheChosenAndTheAwaitedMonth() =
        runTest {
            save(may2023, august2024)
            val store = store()
            store.select("05/2023")
            store.showImported("11/2023")

            stored.clearAll()
            assertNull(store.state.value.selectedMonth)
            assertNull(store.state.value.awaitedMonth)

            save(august2024)
            save(november2023)
            assertEquals("08/2024", store.month)
        }

    @Test
    fun thereIsOneReaderHoweverOftenThePayslipsChange() =
        runTest {
            val store = store()
            repeat(3) {
                save(may2023, august2024)
                store.select("05/2023")
                stored.deletePayslip("05/2023")
            }

            assertEquals(1, dao.readers)
        }

    /** WHY: this store lives as long as the app, so nobody else would ever start the reading again. */
    @Test
    fun aFailedReadIsTriedAgainAfterAGrowingPauseUntilItWorks() =
        runTest {
            save(august2024)
            val failing = FailingReads(stored, failures = 7)
            val store = store(failing)
            assertEquals(1, failing.attempts)
            assertTrue(store.state.value.hasReadFailed)
            assertFalse(store.state.value.isLoaded, "a failed read is not an empty list")

            listOf(1, 2, 4, 8, 16, 30).forEachIndexed { retry, seconds ->
                advanceTimeBy(seconds * 1000L - 1)
                runCurrent()
                assertEquals(retry + 1, failing.attempts, "$seconds s have not passed yet")
                advanceTimeBy(1)
                runCurrent()
                assertEquals(retry + 2, failing.attempts)
            }
            advanceTimeBy(30_000)
            runCurrent()

            assertFalse(store.state.value.hasReadFailed)
            assertEquals("08/2024", store.month)
        }

    @Test
    fun whenTheReadingBreaksLaterTheLastListStaysAndThePauseStartsSmallAgain() =
        runTest {
            save(may2023, august2024)
            val breaking = FailingReads(stored, failures = 2)
            val store = store(breaking)
            advanceTimeBy(3_001)
            store.select("05/2023")

            breaking.breakNow()
            assertTrue(store.state.value.hasReadFailed)
            assertEquals("05/2023", store.month)
            assertEquals(2, store.state.value.payslips.size)

            stored.deletePayslip("05/2023")
            advanceTimeBy(1_001)
            assertFalse(store.state.value.hasReadFailed)
            assertEquals("08/2024", store.month)
        }
}

/** A payslip stream whose first [failures] reads fail, and which [breakNow] can break while it is being read. */
private class FailingReads(
    private val dao: FakePayslipDao,
    private val failures: Int,
) : PayslipDao by dao {
    var attempts = 0
        private set
    private var breaks = CompletableDeferred<Unit>()

    fun breakNow() {
        breaks.complete(Unit)
    }

    override fun getAllPayslips() =
        flow {
            if (++attempts <= failures) throw IllegalStateException("no answer")
            breaks = CompletableDeferred()
            emitAll(
                channelFlow {
                    launch { dao.getAllPayslips().collect { send(it) } }
                    breaks.await()
                    throw IllegalStateException("broke")
                },
            )
        }
}
