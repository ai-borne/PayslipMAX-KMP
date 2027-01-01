package com.payslipmax.pdfparser.testing

import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.database.PayslipDao
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

/**
 * [dao] with a settings row that takes [SETTINGS_DELAY_MS] to read and to write, as on a slow phone. [FakePayslipDao] answers at once, so it
 * hides what happens while the app waits. Use it with test dispatchers that share one scheduler: the delay is then virtual time.
 */
class SlowSettingsDao(
    private val dao: FakePayslipDao = FakePayslipDao(),
) : PayslipDao by dao {
    /** How many times the row was written. */
    var settingsWrites = 0
        private set

    override fun getSettingsFlow(): Flow<AppSettingsEntity?> =
        flow {
            delay(SETTINGS_DELAY_MS)
            emitAll(dao.getSettingsFlow())
        }

    override suspend fun getSettings(): AppSettingsEntity? {
        delay(SETTINGS_DELAY_MS)
        return dao.getSettings()
    }

    override suspend fun insertSettings(settings: AppSettingsEntity) {
        delay(SETTINGS_DELAY_MS)
        settingsWrites++
        dao.insertSettings(settings)
    }

    companion object {
        const val SETTINGS_DELAY_MS = 100L
    }
}
