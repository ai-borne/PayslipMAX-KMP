package com.payslipmax.pdfparser.repository

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.payslipmax.pdfparser.database.PayslipDatabase
import com.payslipmax.pdfparser.database.PayslipDatabaseConstructor

/** On Kotlin/Native, with the production schema in memory as in [PayslipBackupServiceRoomIosTest]. */
class PayslipStoreRoomIosTest : PayslipStoreRoomContract() {
    override fun openDatabase(): PayslipDatabase =
        Room.inMemoryDatabaseBuilder<PayslipDatabase>(factory = { PayslipDatabaseConstructor.initialize() }).setDriver(BundledSQLiteDriver()).build()
}
