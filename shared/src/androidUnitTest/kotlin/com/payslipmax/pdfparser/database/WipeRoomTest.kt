package com.payslipmax.pdfparser.database

import android.content.Context
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import com.payslipmax.pdfparser.crypto.ContextHolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.AfterTest

/** On Android, with the production builder (docs/Plan/17 P10). */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class WipeRoomTest : WipeRoomContract() {
    override fun openDatabase(): PayslipDatabase {
        ContextHolder.context = ApplicationProvider.getApplicationContext<Context>()
        return getDatabaseBuilder().setDriver(AndroidSQLiteDriver()).build()
    }

    @AfterTest
    fun forgetTheContext() {
        ContextHolder.context = null
    }
}
