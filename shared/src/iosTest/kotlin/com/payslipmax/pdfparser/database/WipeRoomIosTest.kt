package com.payslipmax.pdfparser.database

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver

/** On Kotlin/Native, with the production schema in memory (docs/Plan/17 P10). */
class WipeRoomIosTest : WipeRoomContract() {
    override fun openDatabase(): PayslipDatabase =
        Room.inMemoryDatabaseBuilder<PayslipDatabase>(factory = { PayslipDatabaseConstructor.initialize() }).setDriver(BundledSQLiteDriver()).build()
}
