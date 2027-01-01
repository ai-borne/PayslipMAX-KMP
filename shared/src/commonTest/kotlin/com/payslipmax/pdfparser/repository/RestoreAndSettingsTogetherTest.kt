package com.payslipmax.pdfparser.repository

import com.payslipmax.pdfparser.crypto.Secret
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.database.BackupRows
import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.repository.backup.SettingsBackup
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.SlowSettingsDao
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * A Replace restore writes the settings row inside its own transaction, so it cannot use `update { }`. It takes the same queue instead
 * (docs/Plan/17 P5): a setting changed while a restore runs is neither lost nor written back with the values from before the restore.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RestoreAndSettingsTogetherTest {
    private val stored = FakePayslipDao()
    private val slowDao = SlowSettingsDao(stored)
    private var failReplace = false

    /** The transaction takes [TRANSACTION_MS], as a large backup does; the fake itself writes everything at the end of it. */
    private val dao =
        object : PayslipDao by slowDao {
            override suspend fun replaceWithBackup(
                rows: BackupRows,
                settings: AppSettingsEntity,
            ) {
                delay(TRANSACTION_MS)
                if (failReplace) throw IllegalStateException("made-up failure")
                stored.replaceWithBackup(rows, settings)
            }
        }
    private val store = AppSettingsStore(dao)

    private fun TestScope.service() = PayslipBackupService(dao, StandardTestDispatcher(testScheduler), settingsStore = store)

    private val backup = backupBytes(PortableBackup(3, listOf(goodRow("08/2024")), emptyList(), SettingsBackup(appTheme = "light", profileName = "From Backup")))

    private fun TestScope.restoring() = async { service().restore(backup, Secret.of(BACKUP_PASSWORD), RestoreMode.REPLACE) }

    private suspend fun row() = assertNotNull(stored.getSettings())

    @Test
    fun aSettingChangedDuringARestoreIsKeptAndBringsNothingOldBack() =
        runTest {
            stored.insertSettings(AppSettingsEntity(appTheme = "system", profileName = "Before", isLockEnabled = true, appPinHash = "hash"))
            val restore = restoring()
            advanceTimeBy(TRANSACTION_MS / 2)
            assertEquals("Before", row().profileName, "premise: the restore is still writing")

            launch { store.update { it.copy(appTheme = "dark") } }

            assertTrue(restore.await().isSuccess)
            testScheduler.advanceUntilIdle()
            assertEquals("dark", row().appTheme, "the officer's tap is the newest choice")
            assertEquals("From Backup", row().profileName, "the tap must not write the old profile back")
            assertEquals("hash", row().appPinHash, "the PIN stays the device's own")
            assertEquals(listOf("08/2024"), stored.getAllPayslips().first().map { it.dateStr })
        }

    /** The restore keeps the device's own Premium and PIN, so it must read them after a change that is already on its way. */
    @Test
    fun aChangeAlreadyUnderWayIsFinishedBeforeTheRestoreReadsTheRow() =
        runTest {
            val service = service()
            val prepared = service.prepare(MemoryBackupSource(backup), Secret.of(BACKUP_PASSWORD)).getOrThrow()
            launch { store.update { it.copy(isPremiumEnabled = true) } }
            testScheduler.runCurrent()

            prepared.use { service.commit(it, RestoreMode.REPLACE).getOrThrow() }

            assertTrue(row().isPremiumEnabled)
            assertEquals("From Backup", row().profileName)
        }

    @Test
    fun aFailedRestoreLeavesTheRowAndLetsTheNextChangeThrough() =
        runTest {
            stored.insertSettings(AppSettingsEntity(profileName = "Before"))
            failReplace = true

            assertTrue(restoring().await().isFailure)
            store.update { it.copy(appTheme = "dark") }

            assertEquals(AppSettingsEntity(profileName = "Before", appTheme = "dark"), row())
        }

    private companion object {
        const val TRANSACTION_MS = 10_000L
    }
}
