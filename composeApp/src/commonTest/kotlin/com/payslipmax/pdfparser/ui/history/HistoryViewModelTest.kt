package com.payslipmax.pdfparser.ui.history

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.crypto.Secret
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.repository.PayslipBackupService
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.repository.PayslipStore
import com.payslipmax.pdfparser.repository.RestoreMode
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.SyntheticMonths
import com.payslipmax.pdfparser.testing.TransactionalPayslipsDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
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
import kotlin.test.assertTrue

/**
 * WHY (docs/Plan/17 P9): the newest year opens by itself, and a year the officer closed stays closed, whatever happens to the stored payslips.
 * What a dark-mode switch does to it is `TabPlacesInTheAppTest`'s and `HistoryWiringTest`'s: the same instance goes on.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {
    private val fake = FakePayslipDao()
    private val dao = TransactionalPayslipsDao(fake)
    private val repository = PayslipRepository(dao, FakePdfParser(), Dispatchers.Unconfined)
    private lateinit var store: PayslipStore
    private lateinit var history: HistoryViewModel

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() {
        history.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    private val openYears get() = history.uiState.value.openYears

    private fun tapYear(year: Int) = history.toggleYear(year)

    private fun TestScope.openApp() {
        store = PayslipStore(repository, backgroundScope)
        history = HistoryViewModel(store)
    }

    private suspend fun save(vararg months: Pair<Int, Int>) =
        months.forEach { (year, month) -> fake.insertPayslip(SyntheticMonths.payslip(year, month, dsopBalance = 1_100_000.0).toEncryptedEntity()) }

    private val service = PayslipBackupService(dao, Dispatchers.Unconfined)

    private suspend fun backupOfThePhone() = service.export(Secret.of(PASSWORD)).getOrThrow()

    private suspend fun replaceWith(backup: ByteArray) = service.restore(backup, Secret.of(PASSWORD), RestoreMode.REPLACE).getOrThrow()

    @Test
    fun testInitialLoadAutoExpandsLatestYearOnly() =
        runTest(UnconfinedTestDispatcher()) {
            save(2023 to 8, 2024 to 9)
            openApp()

            assertEquals(setOf(2024), openYears)
        }

    @Test
    fun testToggleOlderYearLeavesLatestYearExpanded() =
        runTest(UnconfinedTestDispatcher()) {
            save(2023 to 8, 2024 to 9)
            openApp()

            tapYear(2023)
            assertEquals(setOf(2024, 2023), openYears)

            tapYear(2023)
            assertEquals(setOf(2024), openYears)
        }

    @Test
    fun testNewLatestYearAutoExpandsAdditively() =
        runTest(UnconfinedTestDispatcher()) {
            save(2023 to 8, 2024 to 9)
            openApp()
            tapYear(2023)

            save(2025 to 1)

            assertEquals(setOf(2024, 2023, 2025), openYears)
        }

    @Test
    fun testSelectHistoryDetailPayslipSetsIdWithoutTouchingSelectedPayslip() =
        runTest(UnconfinedTestDispatcher()) {
            save(2023 to 8, 2024 to 9)
            openApp()
            val years = openYears

            history.openPayslip("08/2023")

            assertEquals("08/2023", history.uiState.value.openedPayslip)
            assertEquals("09/2024", store.state.value.selectedMonth, "the app stays on its month")
            assertEquals(years, openYears)
        }

    /** WHY: another month of a year the officer closed is no reason to open it. */
    @Test
    fun anotherMonthOfTheNewestYearDoesNotOpenItAgain() =
        runTest(UnconfinedTestDispatcher()) {
            save(2024 to 9)
            openApp()
            tapYear(2024)

            save(2024 to 10)

            assertEquals(emptySet(), openYears)
        }

    /** WHY: History would draw all years closed for a moment, and a list that is too short for it loses the officer's place. */
    @Test
    fun noYearIsKnownBeforeThePayslipsHaveBeenRead() =
        runTest(UnconfinedTestDispatcher()) {
            save(2024 to 9)
            dao.breakReading(IllegalStateException("made up"))
            openApp()
            assertEquals(false, history.uiState.value.areYearsKnown)

            dao.repairReading()
            advanceTimeBy(60_000)
            assertEquals(true, history.uiState.value.areYearsKnown)
            assertEquals(setOf(2024), openYears)
        }

    @Test
    fun whenTheNewestYearIsDeletedTheNextOneOpens() =
        runTest(UnconfinedTestDispatcher()) {
            save(2023 to 8, 2024 to 9)
            openApp()

            dao.deletePayslip("09/2024")

            assertTrue(2023 in openYears)
        }

    /** Old fault: it opened again. */
    @Test
    fun whenTheNewestYearIsDeletedAYearTheOfficerClosedStaysClosed() =
        runTest(UnconfinedTestDispatcher()) {
            save(2023 to 8, 2024 to 9)
            openApp()
            tapYear(2023)
            tapYear(2023)
            assertEquals(setOf(2024), openYears, "premise: 2023 was opened and closed")

            dao.deletePayslip("09/2024")

            assertEquals(emptySet(), openYears)
        }

    /** Old fault: after "Delete all data" the first import landed in a closed year. */
    @Test
    fun afterDeletingEverythingTheFirstImportOpensItsYearEvenIfItHadBeenClosed() =
        runTest(UnconfinedTestDispatcher()) {
            save(2024 to 9)
            openApp()
            tapYear(2024)

            dao.clearAllUserData()
            save(2024 to 9)

            assertEquals(setOf(2024), openYears)
        }

    @Test
    fun aReplaceWithTheSameYearsChangesNoYear() =
        runTest(UnconfinedTestDispatcher()) {
            save(2022 to 3, 2023 to 8, 2024 to 8)
            val backup = backupOfThePhone()
            save(2024 to 9)
            openApp()
            tapYear(2022)
            tapYear(2024)

            replaceWith(backup)

            assertEquals(3, store.state.value.payslips.size, "premise: replaced")
            assertEquals(setOf(2022), openYears)
        }

    @Test
    fun aReplaceWithoutTheNewestYearOpensTheNewestYearItHas() =
        runTest(UnconfinedTestDispatcher()) {
            save(2022 to 3, 2023 to 8)
            val backup = backupOfThePhone()
            save(2024 to 9)
            openApp()

            replaceWith(backup)

            assertEquals(2, store.state.value.payslips.size, "premise: replaced")
            assertTrue(2023 in openYears)
        }

    /** Owner, 2027-01-02: "cannot be read" is not "no payslips". */
    @Test
    fun aFailedReadOfThePayslipsForgetsNoYear() =
        runTest(UnconfinedTestDispatcher()) {
            save(2022 to 3, 2023 to 8, 2024 to 9)
            openApp()
            tapYear(2022)
            tapYear(2024)

            dao.breakReading(IllegalStateException("made up"))
            assertTrue(store.state.value.hasReadFailed, "premise: the read failed")
            assertEquals(setOf(2022), openYears)

            dao.repairReading()
            advanceTimeBy(60_000)
            assertEquals(false, store.state.value.hasReadFailed, "premise: read again")
            assertEquals(setOf(2022), openYears)
        }

    private companion object {
        const val PASSWORD = "Pass#12345"
    }
}
