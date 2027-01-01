package com.payslipmax.pdfparser.repository

import android.content.Context
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import com.payslipmax.pdfparser.crypto.ContextHolder
import com.payslipmax.pdfparser.database.PayslipDatabase
import com.payslipmax.pdfparser.database.getDatabaseBuilder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.AfterTest

/** On Android, with the production builder as in [PayslipBackupServiceRoomTest]. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class PayslipStoreRoomTest : PayslipStoreRoomContract() {
    override fun openDatabase(): PayslipDatabase {
        ContextHolder.context = ApplicationProvider.getApplicationContext<Context>()
        return getDatabaseBuilder().setDriver(AndroidSQLiteDriver()).build()
    }

    @AfterTest
    fun forgetTheContext() {
        ContextHolder.context = null
    }
}
