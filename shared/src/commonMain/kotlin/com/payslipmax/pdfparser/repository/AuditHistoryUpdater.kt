package com.payslipmax.pdfparser.repository

import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Keeps the audit history (ledger, insights, letters) in step with the stored payslips as the officer sees them, corrections applied
 * (docs/Plan/17 P7). The payslips are already saved when it is called, so a failure is logged and never fails the action that called it;
 * the next refresh or the next start finishes the job. How a month is audited is [FinancialIntelligenceRepository]'s job.
 */
class AuditHistoryUpdater(
    store: PayslipStore,
    private val repository: PayslipRepository,
    private val intelligence: FinancialIntelligenceRepository,
    gate: StoredDataGate,
    scope: CoroutineScope,
) {
    init {
        // Once per app start, e.g. after a restore from before backups rebuilt the history. It never throws. The payslips are read again inside
        // the gate, because a wipe may have come in between.
        scope.launch {
            store.loadedPayslips.first()
            gate.job { intelligence.repairAuditHistoryIfIncomplete(store.loadedPayslips.first()) }
        }
    }

    /** After a saved correction or a re-parse. Asks the database, because the store's list may not have caught up with the change yet. */
    suspend fun refresh() = withoutFailing("refresh") { intelligence.rebuildAuditHistory(repository.getAllPayslips().first()) }

    /**
     * After an import: the stored payslip with its corrections, so the history never holds a value the officer has already fixed. Nothing when the
     * month was deleted in the meantime: its figures must not come back.
     */
    suspend fun auditImported(imported: ParsedPayslip) =
        withoutFailing("of an import") {
            repository.getPayslipByDate(imported.dateStr)?.let { intelligence.processPayslipAndRunAnalysis(it) }
        }

    private suspend fun withoutFailing(
        what: String,
        audit: suspend () -> Unit,
    ) {
        try {
            audit()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The type only: a message can quote a payslip (docs/Plan/14a P10).
            Logger.e("AuditHistoryUpdater", "Audit history $what failed: ${e::class.simpleName}")
        }
    }
}
