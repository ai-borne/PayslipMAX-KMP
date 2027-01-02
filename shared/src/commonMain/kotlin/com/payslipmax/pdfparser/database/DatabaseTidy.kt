package com.payslipmax.pdfparser.database

import androidx.room.useWriterConnection
import kotlinx.coroutines.delay

private const val TRIES = 3
private const val PAUSE_MS = 100L

/** [emptyWriteAheadLog] for the app's one database; a test without a database file has nothing to tidy. */
fun interface DatabaseTidy {
    suspend fun tidy()
}

/**
 * Moves what the write-ahead log holds into the database and empties the log file, so the bytes of deleted rows do not stay readable there until
 * the app closes (docs/Plan/17 P10). SQLite refuses while a screen is still reading, so it is tried again shortly after.
 */
suspend fun PayslipDatabase.emptyWriteAheadLog() {
    repeat(TRIES) { attempt ->
        if (attempt > 0) delay(PAUSE_MS)
        val isBusy =
            useWriterConnection { connection ->
                connection.usePrepared("PRAGMA wal_checkpoint(TRUNCATE)") { it.step() && it.getLong(0) != 0L }
            }
        if (!isBusy) return
    }
    error("The database is busy")
}
