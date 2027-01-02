package com.payslipmax.pdfparser.ui

import com.payslipmax.pdfparser.database.LedgerRecordEntity
import com.payslipmax.pdfparser.logging.Logger
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

/** How long History and Insights may wait for the ledger before they show the payslips without it. */
internal val LEDGER_WAIT = 1.seconds

/**
 * The ledger, but never a reason to keep the payslips from the officer (owner, 2027-01-02): if it is not read within [LEDGER_WAIT], or cannot be
 * read, [otherwise] is the answer. A ledger that comes later still follows.
 */
internal fun Flow<List<LedgerRecordEntity>>.neverLate(otherwise: () -> List<LedgerRecordEntity>): Flow<List<LedgerRecordEntity>> =
    channelFlow {
        val tooLate =
            launch {
                delay(LEDGER_WAIT)
                send(otherwise())
            }
        catch { failure ->
            // The type only: a message can quote a row (docs/Plan/14a P10).
            Logger.e("LedgerOnTime", "Reading the ledger failed: ${failure::class.simpleName}")
            emit(otherwise())
        }.collect { records ->
            tooLate.cancel()
            send(records)
        }
    }
