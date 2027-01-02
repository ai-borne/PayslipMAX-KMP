package com.payslipmax.pdfparser.database

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.payslipmax.pdfparser.repository.deletePrivateFile
import com.payslipmax.pdfparser.repository.writePrivateFile
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.test.runTest
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID
import platform.posix.memcpy
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * WHY (docs/Plan/17 P10): deleted payslips and letters stayed readable in the database's files for as long as the app stayed open. Uses a real file
 * and the SQLite both phones ship with; the JVM tests have to use Android's own, which keeps no such side file there.
 */
@OptIn(ExperimentalForeignApi::class)
class DatabaseTidyIosTest {
    private val folder = "${NSTemporaryDirectory().trimEnd('/')}/tidy-${NSUUID().UUIDString}"
    private val path = "$folder/payslips.db"
    private val letter = "LETTER-MADE-UP"

    @BeforeTest
    fun makeTheFolder() = writePrivateFile("$folder/made.txt", byteArrayOf(1))

    @AfterTest
    fun removeTheFolder() {
        deletePrivateFile(folder)
    }

    private fun isReadableIn(file: String): Boolean {
        val data = NSFileManager.defaultManager.contentsAtPath(file) ?: return false
        val bytes = ByteArray(data.length.toInt())
        if (bytes.isNotEmpty()) bytes.usePinned { memcpy(it.addressOf(0), data.bytes, data.length) }
        return letter in bytes.decodeToString()
    }

    private fun filesThatShowTheLetter() = listOf(path, "$path-wal").filter(::isReadableIn)

    @Test
    fun nothingOfADeletedLetterStaysReadableWhileTheAppIsOpen() =
        runTest {
            val database = Room.databaseBuilder<PayslipDatabase>(path, factory = { PayslipDatabaseConstructor.initialize() }).setDriver(BundledSQLiteDriver()).build()
            database.payslipDao().insertRepresentationDraft(RepresentationDraftEntity("x", "02/2031", "TYPE", "TO", "S", letter.repeat(50), 2L))
            database.payslipDao().clearAllUserData()
            assertTrue(filesThatShowTheLetter().isNotEmpty(), "premise: deleting alone leaves the bytes")

            database.emptyWriteAheadLog()

            assertEquals(emptyList(), filesThatShowTheLetter())
            database.close()
        }
}
