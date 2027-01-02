package com.payslipmax.pdfparser.ui.history

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.crypto.Secret
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.PayslipBackupService
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.repository.PayslipStore
import com.payslipmax.pdfparser.repository.RestoreMode
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.SyntheticMonths
import com.payslipmax.pdfparser.testing.TransactionalPayslipsDao
import com.payslipmax.pdfparser.ui.PayslipViewModel
import com.payslipmax.pdfparser.ui.testPayslipViewModel
import com.payslipmax.pdfparser.ui.toggleHistoryYearExpanded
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
 * The store outlives the view model here, as in the app.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HistoryYearsTest {
    private val fake = FakePayslipDao()
    private val dao = TransactionalPayslipsDao(fake)
    private val repository = PayslipRepository(dao, FakePdfParser(), Dispatchers.Unconfined)
    private lateinit var history: PayslipViewModel

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() {
        history.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    private val openYears get() = history.uiState.value.expandedHistoryYears

    private fun tapYear(year: Int) = history.toggleHistoryYearExpanded(year)

    private fun TestScope.newStore() = PayslipStore(repository, backgroundScope)

    private fun openApp(store: PayslipStore) {
        history = testPayslipViewModel(repository, AppSettingsStore(dao), payslipStore = store)
    }

    private suspend fun save(vararg months: Pair<Int, Int>) =
        months.forEach { (year, month) -> fake.insertPayslip(SyntheticMonths.payslip(year, month, dsopBalance = 1_100_000.0).toEncryptedEntity()) }

    private val service = PayslipBackupService(dao, Dispatchers.Unconfined)

    private suspend fun backupOfThePhone() = service.export(Secret.of(PASSWORD)).getOrThrow()

    private suspend fun replaceWith(backup: ByteArray) = service.restore(backup, Secret.of(PASSWORD), RestoreMode.REPLACE).getOrThrow()

    @Test
    fun whenTheNewestYearIsDeletedTheNextOneOpens() =
        runTest(UnconfinedTestDispatcher()) {
            save(2023 to 8, 2024 to 9)
            openApp(newStore())

            dao.deletePayslip("09/2024")

            assertTrue(2023 in openYears)
        }

    /** Fault 3 of P9: this should stay closed. */
    @Test
    fun whenTheNewestYearIsDeletedAYearTheOfficerClosedOpensAgain() =
        runTest(UnconfinedTestDispatcher()) {
            save(2023 to 8, 2024 to 9)
            openApp(newStore())
            tapYear(2023)
            tapYear(2023)
            assertEquals(setOf(2024), openYears, "premise: 2023 was opened and closed")

            dao.deletePayslip("09/2024")

            assertTrue(2023 in openYears)
        }

    /** Fault 1 of P9: a dark-mode switch builds a new view model over the same store. */
    @Test
    fun aRebuiltAppForgetsWhatWasOpenedAndClosed() =
        runTest(UnconfinedTestDispatcher()) {
            save(2023 to 8, 2024 to 9)
            val store = newStore()
            openApp(store)
            tapYear(2023)
            tapYear(2024)
            assertEquals(setOf(2023), openYears)

            openApp(store)

            assertEquals(setOf(2024), openYears)
        }

    /** Fault 7 of P9: the newest year of a fresh start should open. */
    @Test
    fun afterDeletingEverythingAClosedYearIsStillClosedWhenItIsImportedAgain() =
        runTest(UnconfinedTestDispatcher()) {
            save(2024 to 9)
            openApp(newStore())
            tapYear(2024)

            dao.clearAllUserData()
            save(2024 to 9)

            assertEquals(emptySet(), openYears)
        }

    @Test
    fun aReplaceWithTheSameYearsChangesNoYear() =
        runTest(UnconfinedTestDispatcher()) {
            save(2022 to 3, 2023 to 8, 2024 to 8)
            val backup = backupOfThePhone()
            save(2024 to 9)
            openApp(newStore())
            tapYear(2022)
            tapYear(2024)

            replaceWith(backup)

            assertEquals(3, history.storedPayslips.value.payslips.size, "premise: replaced")
            assertEquals(setOf(2022), openYears)
        }

    @Test
    fun aReplaceWithoutTheNewestYearOpensTheNewestYearItHas() =
        runTest(UnconfinedTestDispatcher()) {
            save(2022 to 3, 2023 to 8)
            val backup = backupOfThePhone()
            save(2024 to 9)
            openApp(newStore())

            replaceWith(backup)

            assertEquals(2, history.storedPayslips.value.payslips.size, "premise: replaced")
            assertTrue(2023 in openYears)
        }

    /** Owner, 2027-01-02: "cannot be read" is not "no payslips". */
    @Test
    fun aFailedReadOfThePayslipsForgetsNoYear() =
        runTest(UnconfinedTestDispatcher()) {
            save(2022 to 3, 2023 to 8, 2024 to 9)
            openApp(newStore())
            tapYear(2022)
            tapYear(2024)

            dao.breakReading(IllegalStateException("made up"))
            assertTrue(history.storedPayslips.value.hasReadFailed, "premise: the read failed")
            assertEquals(setOf(2022), openYears)

            dao.repairReading()
            advanceTimeBy(60_000)
            assertEquals(false, history.storedPayslips.value.hasReadFailed, "premise: read again")
            assertEquals(setOf(2022), openYears)
        }

    private companion object {
        const val PASSWORD = "Pass#12345"
    }
}
