package com.payslipmax.pdfparser.repository

import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.database.PayslipDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The one owner of the settings row: app lock, Premium, theme, profile and telemetry choice (docs/Plan/17 P5). The whole app shares one,
 * because changes wait for each other only when they stand in the same queue.
 *
 * It keeps no copy and never makes up a value: the first thing a reader gets is the database's answer. The defaults say "no lock", so a
 * default handed out while the database is still being read would open a locked app. Never log the row: it holds the PIN hash and the PAN.
 */
class AppSettingsStore(
    private val payslipDao: PayslipDao,
) {
    private val queue = Mutex()

    /** The row now, and again after every change. A phone that never saved a setting gets the defaults, once the database has said so. */
    val settings: Flow<AppSettingsEntity> = payslipDao.getSettingsFlow().map { it ?: AppSettingsEntity() }

    /** The row as the database holds it now. */
    suspend fun current(): AppSettingsEntity = payslipDao.getSettings() ?: AppSettingsEntity()

    /**
     * The only way to change a setting. Changes run one at a time, each on the row the one before it left, so none puts an old value back
     * (bug B6). A change that changes nothing is not written. [change] cannot suspend, so it cannot wait for another update and deadlock.
     */
    suspend fun update(change: (AppSettingsEntity) -> AppSettingsEntity) =
        queue.withLock {
            val before = current()
            val after = change(before)
            if (after != before) payslipDao.insertSettings(after)
        }

    /**
     * For the Replace restore only, which must write the row in one transaction with the payslips: [write] gets the row and no update runs
     * until it ends. An update made meanwhile waits and then changes the restored row. [write] must not call [update]: it would wait for itself.
     */
    internal suspend fun <T> holdDuring(write: suspend (AppSettingsEntity) -> T): T = queue.withLock { write(current()) }
}
