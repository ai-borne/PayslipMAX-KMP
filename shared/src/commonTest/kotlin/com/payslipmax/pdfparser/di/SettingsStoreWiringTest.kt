package com.payslipmax.pdfparser.di

import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.parser.PdfParser
import com.payslipmax.pdfparser.part2.data.InMemoryLastBackupStorage
import com.payslipmax.pdfparser.part2.data.LastBackupStorage
import com.payslipmax.pdfparser.part2.data.Part2Dao
import com.payslipmax.pdfparser.part2.space.FreeSpaceReader
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.PayslipBackupService
import com.payslipmax.pdfparser.testing.FakeFreeSpaceReader
import com.payslipmax.pdfparser.testing.FakePart2Dao
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertSame

class SettingsStoreWiringTest {
    /**
     * WHY (docs/Plan/17 P5): a REPLACE restore writes the settings row, and it waits for the other changes only inside the same store. The
     * service has a default store for tests, so a forgotten argument here would compile and bring bug B6 back for restores.
     */
    @Test
    fun theRestoreQueuesInTheAppsOneSettingsStore() {
        val leaves =
            module {
                single<PayslipDao> { FakePayslipDao() }
                single<Part2Dao> { FakePart2Dao() }
                single<LastBackupStorage> { InMemoryLastBackupStorage() }
                single<FreeSpaceReader> { FakeFreeSpaceReader() }
                single<PdfParser> { FakePdfParser() }
            }
        val koin = koinApplication { modules(sharedModule, leaves) }.koin

        assertSame(koin.get<AppSettingsStore>(), koin.get<AppSettingsStore>())
        assertSame(koin.get<AppSettingsStore>(), koin.get<PayslipBackupService>().settingsStore)
    }
}
