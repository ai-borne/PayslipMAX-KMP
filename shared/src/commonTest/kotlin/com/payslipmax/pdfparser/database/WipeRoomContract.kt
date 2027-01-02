package com.payslipmax.pdfparser.database

import androidx.room.useReaderConnection
import com.payslipmax.pdfparser.part2.data.Part2EntryEntity
import com.payslipmax.pdfparser.part2.data.Part2OrderEntity
import com.payslipmax.pdfparser.part2.data.Part2PageEntity
import com.payslipmax.pdfparser.repository.toLedgerRecordEntity
import com.payslipmax.pdfparser.testing.SyntheticMonths
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * WHY (docs/Plan/17 P10): "delete all" promises that nothing made from the payslips stays. The tables are read from the real database, so a table
 * added later fails here until it is wiped too. Run on Android by `WipeRoomTest` and on Kotlin/Native by `WipeRoomIosTest`.
 */
abstract class WipeRoomContract {
    private lateinit var database: PayslipDatabase
    private val dao get() = database.payslipDao()

    /** Everything the officer set, none of it at its default. */
    private val settings =
        AppSettingsEntity(
            isPremiumEnabled = true,
            appTheme = "dark",
            isLockEnabled = true,
            appPinHash = "made-up-hash",
            profileName = "Test Officer",
            profileCdaNumber = "00/000/000000X",
            profilePanNumber = "MADE-UP-PAN",
            useLocalAi = true,
            isTelemetryEnabled = false,
        )

    protected abstract fun openDatabase(): PayslipDatabase

    @BeforeTest
    fun open() {
        database = openDatabase()
    }

    @AfterTest
    fun close() = database.close()

    private suspend fun query(sql: String): List<String> =
        database.useReaderConnection { connection ->
            connection.usePrepared(sql) { rows -> buildList { while (rows.step()) add(rows.getText(0)) } }
        }

    /** Every table but the settings and the two that belong to Android and Room. */
    private suspend fun dataTables() =
        query("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'") - setOf("app_settings", "android_metadata", "room_master_table")

    private suspend fun rowsPerTable() = dataTables().associateWith { query("SELECT COUNT(*) FROM $it").single().toInt() }

    private suspend fun fillEveryTable() {
        val bytes = byteArrayOf(1)
        dao.insertSettings(settings)
        val payslip = SyntheticMonths.payslip(2024, 8, dsopBalance = 1_100_000.0)
        dao.insertPayslip(payslip.toEncryptedEntity())
        dao.insertPayslipPdf(PayslipPdfEntity(MONTH, bytes))
        dao.insertCorrection(PayslipCorrectionEntity(MONTH, "made up"))
        dao.insertLedgerRecord(payslip.toLedgerRecordEntity())
        dao.insertFinancialInsight(FinancialInsightEntity("i", MONTH, "c", "t", "m", "s", 1L))
        dao.insertRepresentationDraft(RepresentationDraftEntity("d", MONTH, "t", "r", "s", "b", 1L))
        dao.insertDismissedDraft(DismissedDraftEntity(MONTH, "t"))
        dao.insertGuideNote(GuideNoteEntity("card", "made up"))
        dao.insertPart2Entries(listOf(Part2EntryEntity("e", bytes)))
        dao.insertPart2Orders(listOf(Part2OrderEntity("o", bytes)))
        dao.insertPart2Pages(listOf(Part2PageEntity("p", "o", 0, bytes)))
    }

    @Test
    fun aWipeEmptiesEveryTableAndKeepsTheSettingsRow() =
        runTest {
            fillEveryTable()
            assertEquals(dataTables().associateWith { 1 }, rowsPerTable(), "premise: one row in every table; fill a new table here")

            dao.clearAllUserData()

            assertEquals(dataTables().associateWith { 0 }, rowsPerTable())
            assertEquals(settings, dao.getSettings())
        }

    /** WHY: a re-parse reads every PDF first and may write a month back that the officer has deleted since. */
    @Test
    fun aReparsedPayslipIsStoredOnlyWhileItsPdfIs() =
        runTest {
            fillEveryTable()
            val reparsed = SyntheticMonths.payslip(2024, 8, dsopBalance = 1_200_000.0).toEncryptedEntity()

            assertEquals(true, dao.insertReparsedPayslip(reparsed, MONTH))
            assertEquals(reparsed, dao.getPayslipByDate(MONTH))

            dao.deleteMonth(MONTH)
            assertEquals(false, dao.insertReparsedPayslip(reparsed, MONTH))
            assertEquals(null, dao.getPayslipByDate(MONTH))
        }

    @Test
    fun deletingAMonthTakesItsCorrectionItsPdfAndItsAuditWithIt() =
        runTest {
            fillEveryTable()

            dao.deleteMonth(MONTH)

            val gone = setOf("encrypted_payslips", "payslip_corrections", "payslip_pdfs", "ledger_records", "financial_insights")
            assertEquals(dataTables().associateWith { if (it in gone) 0 else 1 }, rowsPerTable())
        }

    private companion object {
        const val MONTH = "08/2024"
    }
}
