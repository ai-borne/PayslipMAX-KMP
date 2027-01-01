package com.payslipmax.pdfparser.ui.representation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.database.RepresentationDraftEntity
import com.payslipmax.pdfparser.repository.FinancialIntelligenceRepository
import com.payslipmax.pdfparser.ui.UI_STOP_TIMEOUT_MS
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The officer's representation letters: the list the letters screen draws, and saving an edited one. It is one instance per process
 * (a Koin single, see `representationModule`), so a save runs on in [viewModelScope] when the screen closes straight after it, and the
 * next visit starts with the letters already known. Letters are private: never log or report one, nor the text of a failure about one.
 */
class RepresentationViewModel(
    private val repository: FinancialIntelligenceRepository,
) : ViewModel() {
    /** Newest first. Watches the database only while a screen collects it; in between it keeps the last list. */
    val drafts: StateFlow<List<RepresentationDraftEntity>> =
        repository.getAllRepresentationDrafts().stateIn(viewModelScope, SharingStarted.WhileSubscribed(UI_STOP_TIMEOUT_MS), emptyList())

    /** Stores [draft] over the letter with the same id. */
    fun updateDraft(draft: RepresentationDraftEntity) {
        viewModelScope.launch { repository.insertRepresentationDraft(draft) }
    }
}
