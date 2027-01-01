package com.payslipmax.pdfparser.repository

import android.content.Context
import androidx.room.useWriterConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import com.payslipmax.pdfparser.crypto.ContextHolder
import com.payslipmax.pdfparser.crypto.Secret
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.database.DismissedDraftEntity
import com.payslipmax.pdfparser.database.PayslipDatabase
import com.payslipmax.pdfparser.database.getDatabaseBuilder
import com.payslipmax.pdfparser.database.toCorrectionEntity
import com.payslipmax.pdfparser.database.toCorrectionList
import com.payslipmax.pdfparser.repository.backup.DismissedDraftBackupRow
import com.payslipmax.pdfparser.repository.backup.DraftBackupRow
import com.payslipmax.pdfparser.repository.backup.PdfBackupRow
import com.payslipmax.pdfparser.repository.backup.SettingsBackup
import com.payslipmax.pdfparser.repository.backup.toBackupRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * WHY: the fake DAO cannot prove atomicity, because it has no transactions. These tests run the restore
 * against the real production Room database to show that (a) REPLACE really empties every table, and
 * (b) a write that fails part-way through rolls the whole restore back, leaving the device's data as it was.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class PayslipBackupServiceRoomTest {
    private lateinit var database: PayslipDatabase
    private lateinit var service: PayslipBackupService

    @Before
    fun setUp() {
        ContextHolder.context = ApplicationProvider.getApplicationContext<Context>()
        // Production builder so the schema under test is the shipped one; only the driver is swapped
        // because the bundled native driver cannot load on the host JVM.
        database = getDatabaseBuilder().setDriver(AndroidSQLiteDriver()).build()
        service = PayslipBackupService(database.payslipDao(), Dispatchers.Unconfined)
    }

    @After
    fun tearDown() {
        database.close()
        ContextHolder.context = null
    }

    @Test
    fun `REPLACE empties every user table of the real database`() =
        runBlocking {
            val dao = database.payslipDao()
            dao.seedDeviceMonth("01/2023")

            service.restore(backupOf("08/2024"), Secret.of(BACKUP_PASSWORD), RestoreMode.REPLACE).getOrThrow()

            assertEquals(listOf("08/2024"), dao.getAllPayslips().first().map { it.dateStr })
            assertEquals(listOf("08/2024"), dao.getAllPdfs().map { it.dateStr })
            assertTrue(dao.getAllLedgerRecords().first().isEmpty())
            assertTrue(dao.getAllFinancialInsights().first().isEmpty())
            assertTrue(dao.getAllRepresentationDrafts().first().isEmpty())
            assertTrue(dao.getAllDismissedDrafts().isEmpty())
            assertTrue(dao.getAllCorrections().first().isEmpty())
            assertTrue(dao.getAllGuideNotes().first().isEmpty())
        }

    @Test
    fun `a write that fails part-way rolls the whole REPLACE restore back`() =
        runBlocking {
            val dao = database.payslipDao()
            dao.seedDeviceMonth("01/2023")
            val deviceSettings = AppSettingsEntity(appTheme = "dark", isLockEnabled = true, appPinHash = "hash", profileName = "Made Up")
            dao.insertSettings(deviceSettings)
            // The last write of a restore is the correction insert; make it fail so everything before it
            // has already run (the wipe, payslips, PDFs, letters) when the failure hits.
            database.useWriterConnection {
                it.usePrepared(
                    "CREATE TRIGGER fail_correction BEFORE INSERT ON payslip_corrections " +
                        "BEGIN SELECT RAISE(ABORT, 'simulated failure'); END",
                ) { statement -> statement.step() }
            }
            val backup =
                backupBytes(
                    PortableBackup(
                        version = 3,
                        encryptedPayslips = listOf(goodRow("08/2024")),
                        pdfs = listOf(PdfBackupRow("08/2024", byteArrayOf(9))),
                        settings = null,
                        drafts = listOf(DraftBackupRow("d-new", "08/2024", "MISSING_HRA", "PCDA_O_PUNE", "s", "b", 1L)),
                        dismissedDrafts = listOf(DismissedDraftBackupRow("08/2024", "SALARY_DROP")),
                        corrections = listOf(mapOf("basicPay" to 2.0).toCorrectionEntity("08/2024", BACKUP_PASSWORD).toBackupRow()),
                    ),
                )

            val result = service.restore(backup, Secret.of(BACKUP_PASSWORD), RestoreMode.REPLACE)

            assertTrue(result.isFailure)
            assertEquals(listOf("01/2023"), dao.getAllPayslips().first().map { it.dateStr })
            assertEquals(listOf("01/2023"), dao.getAllPdfs().map { it.dateStr })
            assertEquals(1, dao.getAllLedgerRecords().first().size)
            assertEquals(1, dao.getAllFinancialInsights().first().size)
            assertEquals(1, dao.getAllRepresentationDrafts().first().size)
            assertEquals(1, dao.getAllDismissedDrafts().size)
            assertEquals(1, dao.getAllCorrections().first().size)
            assertEquals(1, dao.getAllGuideNotes().first().size, "the device's note survives a rolled-back restore")
            assertEquals(deviceSettings, dao.getSettings(), "the settings are part of the same transaction")
            assertEquals(listOf("d-01/2023"), dao.getAllRepresentationDrafts().first().map { it.id })
        }

    @Test
    fun `letters, deleted-letter records and corrections round-trip through the real database`() =
        runBlocking {
            val dao = database.payslipDao()
            dao.seedDeviceMonth("01/2023")
            val archive = service.export(Secret.of(BACKUP_PASSWORD)).getOrThrow()
            dao.insertDismissedDraft(DismissedDraftEntity("09/2024", "MISSING_TPTA"))

            service.restore(archive, Secret.of(BACKUP_PASSWORD), RestoreMode.REPLACE).getOrThrow()

            assertEquals(listOf("d-01/2023"), dao.getAllRepresentationDrafts().first().map { it.id })
            assertEquals(listOf(DismissedDraftEntity("01/2023", "MISSING_HRA")), dao.getAllDismissedDrafts())
            assertEquals(1.0, dao.getCorrectionByDate("01/2023")!!.toCorrectionList().single().amount)
            assertTrue(dao.getAllLedgerRecords().first().isEmpty(), "derived rows are rebuilt later, never restored")
        }

    /**
     * Docs/Plan/17 P5: the restore and the change run at once on real threads, in whichever order they get their turn. Telemetry is a device
     * setting, so neither order may undo it, and the two must not wait for each other for ever.
     */
    @Test
    fun `a setting changed while a REPLACE runs survives in the real database`() =
        runBlocking {
            val dao = database.payslipDao()
            val store = AppSettingsStore(dao)
            val sharing = PayslipBackupService(dao, Dispatchers.Default, settingsStore = store)
            val backup = backupBytes(PortableBackup(3, listOf(goodRow("08/2024")), emptyList(), SettingsBackup(profileName = "From Backup")))

            withContext(Dispatchers.Default) {
                withTimeout(30_000) {
                    repeat(5) { round ->
                        val allowed = round % 2 == 1
                        val restore = async { sharing.restore(backup, Secret.of(BACKUP_PASSWORD), RestoreMode.REPLACE).getOrThrow() }
                        launch { store.update { it.copy(isTelemetryEnabled = allowed) } }
                        restore.await()
                    }
                }
            }

            assertEquals(false, store.current().isTelemetryEnabled)
            assertEquals("From Backup", store.current().profileName)
        }
}
