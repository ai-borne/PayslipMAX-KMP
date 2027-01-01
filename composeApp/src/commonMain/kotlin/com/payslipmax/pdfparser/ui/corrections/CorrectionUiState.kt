package com.payslipmax.pdfparser.ui.corrections

import com.payslipmax.pdfparser.domain.CorrectionType
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.domain.SingleCorrection
import com.payslipmax.pdfparser.domain.continuing

/** What the payslip page shows of the corrections being made. [session] is null when none are. */
data class CorrectionUiState(
    val session: CorrectionSession? = null,
    /** The stored corrections could not be read, so editing did not open: saving without them would lose them. */
    val hasOpeningFailed: Boolean = false,
) {
    /** The session the officer sees as edit mode, and only on the page of its own month. */
    fun editing(month: String?): CorrectionSession? = session?.takeIf { it.isEditing && it.month == month }
}

/** The corrections to one [month], from the first edit until they are stored. In memory only: [drafts] are pay figures, never log or report them. */
data class CorrectionSession(
    val month: String,
    val drafts: Map<String, SingleCorrection> = emptyMap(),
    /** False for one field put right outside edit mode: it is stored at once, and only a failure makes it an edit mode. */
    val isEditing: Boolean = true,
    val isSaving: Boolean = false,
    val hasSaveFailed: Boolean = false,
    /** What the database held when editing began: the corrections, and the payslip they belong to. */
    internal val stored: Map<String, SingleCorrection> = emptyMap(),
    internal val payslip: ParsedPayslip? = null,
) {
    internal fun with(correction: SingleCorrection): CorrectionSession {
        val earlier = listOf(drafts, stored).mapNotNull { it[correction.fieldKey] }
        val added = earlier.find { it.type == CorrectionType.ADDED }
        return copy(drafts = drafts + (correction.fieldKey to correction.continuing(added)))
    }
}
