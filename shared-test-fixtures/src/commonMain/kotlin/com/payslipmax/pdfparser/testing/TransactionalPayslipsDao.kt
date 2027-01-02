package com.payslipmax.pdfparser.testing

import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.database.BackupRows
import com.payslipmax.pdfparser.database.EncryptedPayslipEntity
import com.payslipmax.pdfparser.database.PayslipDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull

/**
 * [dao] whose readers see a Replace from a backup as one change, as Room's do (proved by `PayslipStoreRoomContract`), and whose payslip stream can
 * break after it has answered. [FakePayslipDao] shows an empty list in between, which a real phone never does. For unconfined test dispatchers:
 * on other threads a reader could still catch the moment in between.
 */
class TransactionalPayslipsDao(
    private val dao: FakePayslipDao = FakePayslipDao(),
) : PayslipDao by dao {
    private val isReplacing = MutableStateFlow(false)
    private val failure = MutableStateFlow<Exception?>(null)

    /** Every reading fails with [cause] until [repairReading]. */
    fun breakReading(cause: Exception) {
        failure.value = cause
    }

    fun repairReading() {
        failure.value = null
    }

    override fun getAllPayslips(): Flow<List<EncryptedPayslipEntity>> =
        combine(dao.getAllPayslips(), isReplacing, failure) { list, replacing, broken ->
            broken?.let { throw it }
            list.takeUnless { replacing }
        }.filterNotNull().distinctUntilChanged()

    override suspend fun replaceWithBackup(
        rows: BackupRows,
        settings: AppSettingsEntity,
    ) {
        isReplacing.value = true
        try {
            dao.replaceWithBackup(rows, settings)
        } finally {
            isReplacing.value = false
        }
    }
}
