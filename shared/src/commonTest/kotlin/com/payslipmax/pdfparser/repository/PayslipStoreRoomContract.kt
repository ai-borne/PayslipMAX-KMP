package com.payslipmax.pdfparser.repository

import com.payslipmax.pdfparser.crypto.Secret
import com.payslipmax.pdfparser.database.PayslipDatabase
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.SyntheticMonths
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/**
 * WHY (docs/Plan/17 P7, bug B4): a Replace deletes every payslip and writes the backup's in one transaction. The fake DAO answers with an empty
 * list in between, which forgets the chosen month, so only the real database shows what the officer gets. Run on Android by
 * `PayslipStoreRoomTest` and on Kotlin/Native by `PayslipStoreRoomIosTest`.
 */
abstract class PayslipStoreRoomContract {
    private lateinit var database: PayslipDatabase
    private lateinit var service: PayslipBackupService
    private lateinit var store: PayslipStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    protected abstract fun openDatabase(): PayslipDatabase

    @BeforeTest
    fun openStore() {
        database = openDatabase()
        service = PayslipBackupService(database.payslipDao(), Dispatchers.Default)
        store = PayslipStore(PayslipRepository(database.payslipDao(), FakePdfParser()), scope)
    }

    @AfterTest
    fun closeStore() {
        runBlocking { scope.coroutineContext.job.cancelAndJoin() }
        database.close()
    }

    private suspend fun save(
        year: Int,
        month: Int,
    ) = database.payslipDao().insertPayslip(SyntheticMonths.payslip(year, month, dsopBalance = 1_100_000.0).toEncryptedEntity())

    private suspend fun waitFor(condition: (StoredPayslips) -> Boolean) = withTimeout(10.seconds) { store.state.first(condition) }

    private suspend fun backupOfThePhone() = service.export(Secret.of(PASSWORD)).getOrThrow()

    private suspend fun replaceWith(backup: ByteArray) = service.restore(backup, Secret.of(PASSWORD), RestoreMode.REPLACE).getOrThrow()

    @Test
    fun aReplaceKeepsTheChosenMonthWhenTheBackupHasIt() =
        runBlocking {
            listOf(5, 6, 7).forEach { save(2024, it) }
            val backup = backupOfThePhone()
            save(2024, 8)
            waitFor { it.payslips.size == 4 }
            store.select("06/2024")

            replaceWith(backup)

            assertEquals("06/2024", waitFor { it.payslips.size == 3 }.selectedMonth)
        }

    @Test
    fun aReplaceShowsTheLatestMonthWhenTheBackupLacksTheChosenOne() =
        runBlocking {
            listOf(5, 6).forEach { save(2024, it) }
            val backup = backupOfThePhone()
            save(2024, 8)
            waitFor { it.payslips.size == 3 }
            store.select("08/2024")

            replaceWith(backup)

            assertEquals("06/2024", waitFor { it.payslips.size == 2 }.selectedMonth)
        }

    /** WHY (docs/Plan/17 P9): History forgets a year whose last payslip is gone. An empty list in the middle of a Replace would make it forget them all. */
    @Test
    fun aReplaceNeverShowsAnEmptyListInBetween() =
        runBlocking {
            listOf(5, 6, 7).forEach { save(2024, it) }
            val backup = backupOfThePhone()
            save(2024, 8)
            waitFor { it.payslips.size == 4 }
            val sizes = MutableStateFlow(emptyList<Int>())
            val watching = scope.launch { PayslipRepository(database.payslipDao(), FakePdfParser()).getAllPayslips().collect { list -> sizes.update { it + list.size } } }
            withTimeout(10.seconds) { sizes.first { 4 in it } }

            replaceWith(backup)

            withTimeout(10.seconds) { sizes.first { it.last() == 3 } }
            watching.cancelAndJoin()
            assertFalse(0 in sizes.value)
        }

    @Test
    fun afterDeletingEverythingNothingIsLeftAndAFreshImportWorks() =
        runBlocking {
            listOf(5, 6).forEach { save(2024, it) }
            waitFor { it.payslips.size == 2 }

            database.payslipDao().clearAllUserData()
            val empty = waitFor { it.payslips.isEmpty() }
            assertTrue(empty.isLoaded && empty.selectedMonth == null)

            save(2023, 5)
            store.showImported("05/2023")
            assertEquals("05/2023", waitFor { it.payslips.isNotEmpty() }.selectedMonth)
        }

    private companion object {
        const val PASSWORD = "Pass#12345"
    }
}
