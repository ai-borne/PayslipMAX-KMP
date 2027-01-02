package com.payslipmax.pdfparser.ui.corrections

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.domain.EntryCategory
import com.payslipmax.pdfparser.domain.SingleCorrection
import com.payslipmax.pdfparser.domain.deletedLine
import com.payslipmax.pdfparser.logging.Logger
import com.payslipmax.pdfparser.repository.AuditHistoryUpdater
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.repository.PayslipStore
import com.payslipmax.pdfparser.repository.StoredDataGate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

/**
 * Takes the officer's corrections to one month from the first edit to stored (docs/Plan/17 P8). The only way a correction is saved. One instance
 * per process (a Koin single, see `correctionModule`): a rebuilt screen finds the edits again, and a save that has started finishes without it.
 */
class CorrectionSessionViewModel(
    private val repository: PayslipRepository,
    private val store: PayslipStore,
    private val auditHistory: AuditHistoryUpdater,
    private val gate: StoredDataGate,
) : ViewModel() {
    private val _uiState = MutableStateFlow(CorrectionUiState())
    val uiState: StateFlow<CorrectionUiState> = _uiState.asStateFlow()

    private var opening: Job? = null
    private var watching: Job? = null

    /** Corrections are read and written as a whole month, so a reading never falls between another save's reading and writing. */
    private val storage = Mutex()
    private val audit = Mutex()

    /** Opens edit mode for [month] with its stored corrections. Until they are read there is no edit mode, so nothing typed can be overwritten. */
    fun start(month: String) {
        val current = _uiState.value.session
        if (current != null && current.isEditing && (current.month == month || current.isSaving)) return
        // A one-field fix that is being stored is waited for below. Anything else left over ends here.
        if (current?.isSaving == true) opening?.cancel() else end()
        opening =
            viewModelScope.launch {
                storage.withLock {
                    val opened = attempt("Reading the corrections") { read(month) }
                    if (_uiState.value.session != null) return@launch // the fix failed, and its value is still on screen
                    _uiState.value = CorrectionUiState(session = opened.getOrNull(), hasOpeningFailed = opened.isFailure)
                    opened.getOrNull()?.let(::watch)
                }
            }
    }

    /** Takes [correction] into the draft; ignored when nothing is being edited, and while a save runs. */
    fun edit(correction: SingleCorrection) =
        _uiState.update { state ->
            val session = state.session?.takeIf { it.isEditing && !it.isSaving } ?: return@update state
            state.copy(session = session.with(correction))
        }

    fun delete(
        fieldKey: String,
        codeHead: String,
        category: EntryCategory,
        originalAmount: Double?,
    ) = edit(deletedLine(fieldKey, codeHead, category, originalAmount))

    /** Stores the draft. A second call while it runs, or after it, does nothing. */
    fun save() {
        val session = _uiState.value.session?.takeIf { it.isEditing && !it.isSaving } ?: return
        val saving = session.copy(isSaving = true, hasSaveFailed = false)
        _uiState.value = CorrectionUiState(saving)
        viewModelScope.launch { gate.job { finish(saving) { saving } } }
    }

    /** Stores one field of [month], put right outside edit mode; ignored while another is being stored. If it fails, edit mode opens with the value in it. */
    fun fixOneField(
        month: String,
        correction: SingleCorrection,
    ) {
        if (_uiState.value.session != null) return
        opening?.cancel()
        val fix = CorrectionSession(month, isEditing = false, isSaving = true)
        _uiState.value = CorrectionUiState(fix)
        viewModelScope.launch { gate.job { finish(fix) { read(month)?.with(correction) } } }
    }

    /** The officer drops the edits. Not while a save runs: it may still fail, and then they are needed. */
    fun cancel() {
        if (_uiState.value.session?.isSaving != true) end()
    }

    /** The payslip page is gone, and the edits with it. A save that runs still finishes. */
    fun leave() = end()

    private fun end() {
        opening?.cancel()
        watching?.cancel()
        _uiState.value = CorrectionUiState()
    }

    /**
     * Stores what [toStore] gives, null when the payslip is gone. [shown] is the session on screen; once it is not, the officer has left and the
     * outcome changes nothing there.
     */
    private suspend fun finish(
        shown: CorrectionSession,
        toStore: suspend () -> CorrectionSession?,
    ) {
        val isStored =
            storage.withLock {
                var session: CorrectionSession? = null
                val saving =
                    attempt("Saving the corrections") {
                        session = toStore()
                        session?.let { write(it) }
                    }
                if (saving.isSuccess && shown.isEditing) waitForTheList(shown.month)
                val unsaved = session?.copy(isEditing = true, isSaving = false, hasSaveFailed = true)?.takeIf { saving.isFailure }
                if (_uiState.value.session === shown) {
                    watching?.cancel()
                    _uiState.value = CorrectionUiState(session = unsaved, hasOpeningFailed = saving.isFailure && unsaved == null)
                    unsaved?.let(::watch)
                }
                saving.isSuccess
            }
        if (isStored) audit.withLock { auditHistory.refresh() }
    }

    /** Null when no such payslip is stored. */
    private suspend fun read(month: String): CorrectionSession? {
        val payslip = repository.getPayslipByDate(month) ?: return null
        val stored = repository.getCorrections(month).associateBy { it.fieldKey }
        return CorrectionSession(month, drafts = stored, stored = stored, payslip = payslip)
    }

    /** Writes nothing when the payslip was deleted or replaced: the edits were made to another one. */
    private suspend fun write(session: CorrectionSession) {
        if (repository.getPayslipByDate(session.month) != session.payslip) return
        repository.saveAllCorrections(session.month, session.drafts.values.toList())
    }

    /** Ends [session] when its payslip is deleted or replaced. Asks the database: the list can still be catching up with the save before. */
    private fun watch(session: CorrectionSession) {
        watching?.cancel()
        watching =
            viewModelScope.launch {
                store.loadedPayslips.collect {
                    val now = attempt("Checking the edited payslip") { repository.getPayslipByDate(session.month) }
                    if (now.isSuccess && now.getOrNull() != session.payslip) cancel()
                }
            }
    }

    /** So that the page does not flash the old figures when edit mode closes. Not for ever: a list that cannot be read must not hold it open. */
    private suspend fun waitForTheList(month: String) {
        val saved = attempt("Reading the saved payslip") { repository.getPayslipByDate(month) }.getOrNull() ?: return
        withTimeoutOrNull(LIST_PATIENCE) {
            store.loadedPayslips.first { list -> list.find { it.dateStr == month }.let { it == null || it == saved } }
        }
    }

    /** Logs the type of a failure only: its message can quote a payslip (docs/Plan/14a P10). */
    private suspend fun <T> attempt(
        what: String,
        step: suspend () -> T,
    ): Result<T> =
        try {
            Result.success(step())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.e("CorrectionSession", "$what failed: ${e::class.simpleName}")
            Result.failure(e)
        }

    private companion object {
        val LIST_PATIENCE = 2.seconds
    }
}
