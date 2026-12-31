package com.payslipmax.pdfparser.repository

import com.payslipmax.pdfparser.crypto.CryptoHelper
import com.payslipmax.pdfparser.crypto.PasswordKey
import com.payslipmax.pdfparser.crypto.SealKey
import com.payslipmax.pdfparser.crypto.Secret
import com.payslipmax.pdfparser.database.hexToByteArray
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.domain.LEGACY_UNREAD_PAN
import com.payslipmax.pdfparser.domain.Officer
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.repository.backup.toBackupRow
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.SyntheticLeaveAccumulation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Payslips and backups saved up to 1.6.5 hold [LEGACY_UNREAD_PAN] where no PAN was read (docs/Plan/17 P1b). It can also be an officer's real masked
 * PAN, and a stored row cannot say which, so it opens as "not read": nobody is shown another officer's PAN, and it never proves ownership.
 */
class StoredUnreadPanTest {
    private val dao = FakePayslipDao()
    private val parser = FakePdfParser()
    private val repository = PayslipRepository(dao, parser, Dispatchers.Unconfined)
    private val backups = PayslipBackupService(dao, Dispatchers.Unconfined)

    private fun payslip(pan: String): ParsedPayslip = SyntheticLeaveAccumulation.payslip(2024, 8).copy(officer = Officer("Officer", "ACC", pan))

    private suspend fun shownPan() = repository.getAllPayslips().first().single().officer.pan

    /** The PAN inside the sealed row itself, read without the app's own [com.payslipmax.pdfparser.database.toDomain]. */
    private fun sealedPan(
        ciphertext: String,
        key: SealKey,
    ) = Json.decodeFromString(ParsedPayslip.serializer(), key.open(ciphertext.hexToByteArray()).getOrThrow().decodeToString()).officer.pan

    private suspend fun storedPan() = sealedPan(dao.getAllPayslips().first().single().ciphertext, PasswordKey(CryptoHelper.getDatabaseSecretKey()))

    @Test
    fun aStoredPayslipWithTheOldStandInOpensWithNoPan() =
        runTest {
            dao.insertPayslip(payslip(LEGACY_UNREAD_PAN).toEncryptedEntity())

            assertEquals("", shownPan())
            assertEquals("", repository.getPayslipByDate(MONTH)?.officer?.pan)
        }

    /** Restoring re-seals each payslip for this phone, so the old stand-in is gone from the row itself, not only from the screen. */
    @Test
    fun aRestoredBackupWithTheOldStandInIsStoredWithNoPan() =
        runTest {
            val oldRow = payslip(LEGACY_UNREAD_PAN).toEncryptedEntity(BACKUP_PASSWORD).toBackupRow()

            backups.restore(backupBytes(PortableBackup(5, listOf(oldRow), pdfs = emptyList(), settings = null)), Secret.of(BACKUP_PASSWORD), RestoreMode.REPLACE).getOrThrow()

            assertEquals("", storedPan())
        }

    /** A backup made now must not carry the old stand-in to another phone. */
    @Test
    fun aNewBackupDoesNotCarryTheOldStandIn() =
        runTest {
            dao.insertPayslip(payslip(LEGACY_UNREAD_PAN).toEncryptedEntity())

            val exported = openBackup(backups.export(Secret.of(BACKUP_PASSWORD)).getOrThrow())

            assertEquals("", sealedPan(exported.backup.encryptedPayslips.single().ciphertext, exported.key))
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
            parser.result = Result.success(payslip(LEGACY_UNREAD_PAN))
            repository.importPayslip(byteArrayOf(1), "pw", "old.pdf")

            for (readNow in listOf("", "AB*****34F")) {
                parser.result = Result.success(payslip(readNow))
                assertEquals(1, repository.reparseAllPayslips("pw").succeeded)
                assertEquals(readNow, shownPan())
                assertEquals(readNow, storedPan(), "the old stand-in is gone from the row itself")
            }
        }

    /** The one officer a re-parse cannot help: their printed PAN is stored as read, and still opens as "not read". Settings is their way out. */
    @Test
    fun aReparseCannotTellTheOldStandInFromAPrintedPan() =
        runTest {
            parser.result = Result.success(payslip(LEGACY_UNREAD_PAN))
            repository.importPayslip(byteArrayOf(1), "pw", "own.pdf")

            assertEquals(1, repository.reparseAllPayslips("pw").succeeded)

            assertEquals("", shownPan())
        }

    private companion object {
        const val MONTH = "08/2024"
    }
}
