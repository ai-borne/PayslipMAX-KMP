package com.payslipmax.pdfparser.repository

import com.payslipmax.pdfparser.crypto.Secret
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.domain.Officer
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.domain.UNREAD_PAN_PLACEHOLDER
import com.payslipmax.pdfparser.repository.backup.toBackupRow
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.SyntheticLeaveAccumulation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** What an officer sees for payslips and backups that hold the old stand-in for a PAN nobody could read (docs/Plan/17 P1b). */
class StoredUnreadPanTest {
    private val dao = FakePayslipDao()
    private val parser = FakePdfParser()
    private val repository = PayslipRepository(dao, parser, Dispatchers.Unconfined)
    private val backups = PayslipBackupService(dao, Dispatchers.Unconfined)

    private fun payslip(pan: String): ParsedPayslip = SyntheticLeaveAccumulation.payslip(2024, 8).copy(officer = Officer("Officer", "ACC", pan))

    private suspend fun shownPan() = repository.getAllPayslips().first().single().officer.pan

    @Test
    fun aStoredPayslipShowsTheOldStandIn() =
        runTest {
            dao.insertPayslip(payslip(UNREAD_PAN_PLACEHOLDER).toEncryptedEntity())

            assertEquals(UNREAD_PAN_PLACEHOLDER, shownPan())
            assertEquals(UNREAD_PAN_PLACEHOLDER, repository.getPayslipByDate(MONTH)?.officer?.pan)
        }

    @Test
    fun aRestoredBackupShowsTheOldStandIn() =
        runTest {
            val oldRow = payslip(UNREAD_PAN_PLACEHOLDER).toEncryptedEntity(BACKUP_PASSWORD).toBackupRow()

            backups.restore(backupBytes(PortableBackup(5, listOf(oldRow), pdfs = emptyList(), settings = null)), Secret.of(BACKUP_PASSWORD), RestoreMode.REPLACE).getOrThrow()

            assertEquals(UNREAD_PAN_PLACEHOLDER, shownPan())
        }

    /** Every other PAN, masked, full or blank, must open exactly as it was stored. */
    @Test
    fun everyOtherPanOpensAsItWasStored() =
        runTest {
            for (pan in listOf("AB*****34F", "ABCPE1234F", "")) {
                dao.insertPayslip(payslip(pan).toEncryptedEntity())
                assertEquals(payslip(pan), repository.getPayslipByDate(MONTH))
            }
        }

    /** A re-parse replaces the stored row, so whatever the parser reads now is what the officer sees from then on. */
    @Test
    fun aReparseReplacesTheOldStandInWithWhatTheParserReadsNow() =
        runTest {
            parser.result = Result.success(payslip(UNREAD_PAN_PLACEHOLDER))
            repository.importPayslip(byteArrayOf(1), "pw", "old.pdf")

            for (readNow in listOf("", "AB*****34F")) {
                parser.result = Result.success(payslip(readNow))
                assertEquals(1, repository.reparseAllPayslips("pw").succeeded)
                assertEquals(readNow, shownPan())
            }
        }

    private companion object {
        const val MONTH = "08/2024"
    }
}
