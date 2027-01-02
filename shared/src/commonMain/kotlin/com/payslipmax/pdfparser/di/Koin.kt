package com.payslipmax.pdfparser.di

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.payslipmax.pdfparser.database.DatabaseTidy
import com.payslipmax.pdfparser.database.PayslipDatabase
import com.payslipmax.pdfparser.database.emptyWriteAheadLog
import com.payslipmax.pdfparser.database.getDatabaseBuilder
import com.payslipmax.pdfparser.parser.PdfParser
import com.payslipmax.pdfparser.part2.data.LastBackupStorage
import com.payslipmax.pdfparser.part2.data.Part2Backup
import com.payslipmax.pdfparser.part2.data.Part2Dao
import com.payslipmax.pdfparser.part2.data.provideLastBackupStorage
import com.payslipmax.pdfparser.part2.space.FreeSpaceGate
import com.payslipmax.pdfparser.part2.space.FreeSpaceReader
import com.payslipmax.pdfparser.part2.space.provideFreeSpaceReader
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.BackupFiles
import com.payslipmax.pdfparser.repository.BackupTelemetry
import com.payslipmax.pdfparser.repository.CardImageShare
import com.payslipmax.pdfparser.repository.DataWiper
import com.payslipmax.pdfparser.repository.FileLetterShare
import com.payslipmax.pdfparser.repository.LetterShare
import com.payslipmax.pdfparser.repository.OpenedPdfCopies
import com.payslipmax.pdfparser.repository.PageShare
import com.payslipmax.pdfparser.repository.PayslipBackupService
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.repository.PrivateCopies
import com.payslipmax.pdfparser.repository.StoredDataGate
import com.payslipmax.pdfparser.repository.platformLeftovers
import com.payslipmax.pdfparser.repository.provideBackupFiles
import com.payslipmax.pdfparser.repository.provideCardImageShare
import com.payslipmax.pdfparser.repository.providePageShare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import org.koin.core.module.Module
import org.koin.dsl.module

val sharedModule: Module =
    module {
        single<PayslipDatabase> {
            getDatabaseBuilder()
                .setDriver(BundledSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                .build()
        }

        single {
            get<PayslipDatabase>().payslipDao()
        }

        // The Part II tables always exist (schema 16), so the DAO and the backup of its rows are bound whatever the flag says;
        // only the repository the screens use is loaded with the feature (see part2Module).
        single<Part2Dao> {
            get<PayslipDatabase>().part2Dao()
        }

        single {
            Part2Backup(get())
        }

        single<LastBackupStorage> {
            provideLastBackupStorage()
        }

        single<PdfParser> {
            com.payslipmax.pdfparser.parser.PlatformPdfParser()
        }

        single {
            PayslipRepository(get(), get())
        }

        // One queue for every change to the settings row, the REPLACE restore included (docs/Plan/17 P5). A second store would be a second queue.
        single { AppSettingsStore(get()) }

        single {
            com.payslipmax.pdfparser.repository.FinancialIntelligenceRepository(get())
        }

        single<BackupFiles> { provideBackupFiles() }
        single<PageShare> { providePageShare() }
        single<CardImageShare> { provideCardImageShare() }
        single<LetterShare> { FileLetterShare() }
        single { OpenedPdfCopies() }
        // The one list of private copies: a kind left out here would survive both a wipe and a fresh start (docs/Plan/17 P10).
        single {
            PrivateCopies(listOf(get<BackupFiles>(), get<PageShare>(), get<CardImageShare>(), get<LetterShare>(), get<OpenedPdfCopies>()) + platformLeftovers())
        }

        // One gate and one wiper: with two, a wipe would not know of a running job, nor a screen of a wipe.
        single { StoredDataGate() }
        single { DatabaseTidy { get<PayslipDatabase>().emptyWriteAheadLog() } }
        single { DataWiper(get(), get(), get(), get(), get()) }
        // One reader of free space, and one gate over it, for the Bank's scans and the backup's checks (docs/Plan/14a P6).
        single<FreeSpaceReader> { provideFreeSpaceReader() }
        single { FreeSpaceGate(get()) }
        single {
            PayslipBackupService(
                get(),
                payslipRepository = get(),
                intelligence = get(),
                part2Backup = get(),
                lastBackup = get(),
                space = get(),
                settingsStore = get(),
            )
        }

        single<com.payslipmax.pdfparser.telemetry.CrashReporter> {
            com.payslipmax.pdfparser.telemetry.provideCrashReporter()
        }

        // A failed backup or restore sends code-only keys, and only while the officer allows telemetry (read from the settings).
        single { BackupTelemetry(get(), get()) }

        single {
            com.payslipmax.pdfparser.telemetry.InstallationIdManager()
        }
    }
