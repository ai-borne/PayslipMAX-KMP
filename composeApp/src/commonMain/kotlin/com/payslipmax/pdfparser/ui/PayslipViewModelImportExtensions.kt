package com.payslipmax.pdfparser.ui

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.repository.StoredPayslips
import com.payslipmax.pdfparser.ui.theme.AppStrings
import com.payslipmax.pdfparser.ui.theme.ImportStrings
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

fun formatFileSize(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> {
            val mb = bytes.toDouble() / (1024 * 1024)
            val rounded = (mb * 10).toLong() / 10.0
            "$rounded MB"
        }
    }
}

fun isValidPdfBytes(bytes: ByteArray): Boolean {
    if (bytes.size < 4) return false
    return bytes[0] == 0x25.toByte() && // %
        bytes[1] == 0x50.toByte() && // P
        bytes[2] == 0x44.toByte() && // D
        bytes[3] == 0x46.toByte() // F
}

private fun isPasswordError(message: String): Boolean {
    val lower = message.lowercase()
    return lower.contains("password") ||
        lower.contains("encrypt") ||
        message.contains("InvalidPasswordException")
}

fun PayslipViewModel.onFilePicked(
    bytes: ByteArray,
    filename: String,
) {
    if (!isValidPdfBytes(bytes)) {
        _uiState.update { it.copy(importUiState = ImportUiState.Failure(ImportStrings.errInvalidPdf)) }
        return
    }
    pendingImportPdfBytes = bytes
    pendingImportFilename = filename
    _uiState.update { it.copy(importUiState = ImportUiState.InspectingFile(filename)) }

    viewModelScope.launch {
        val before = payslipStore.state.value
        val result = repository.importPayslip(bytes, "", filename)
        if (result.isSuccess) {
            handleSuccessfulImport(result.getOrThrow(), before)
        } else {
            val rawMessage = result.exceptionOrNull()?.message.orEmpty()
            if (isPasswordError(rawMessage)) {
                _uiState.update {
                    it.copy(
                        importUiState =
                            ImportUiState.PasswordRequired(
                                fileName = filename,
                                formattedFileSize = formatFileSize(bytes.size.toLong()),
                            ),
                    )
                }
            } else {
                _uiState.update { it.copy(importUiState = ImportUiState.Failure(resolveFriendlyError(rawMessage))) }
            }
        }
    }
}

fun PayslipViewModel.onSubmitImportPassword() {
    val currentState = _uiState.value.importUiState as? ImportUiState.PasswordRequired ?: return
    val password = currentState.passwordInput
    if (password.isBlank()) return

    val bytes = pendingImportPdfBytes ?: return
    val filename = pendingImportFilename ?: "payslip.pdf"

    _uiState.update { it.copy(importUiState = currentState.copy(isDecrypting = true, errorMessage = null)) }

    viewModelScope.launch {
        val before = payslipStore.state.value
        val result = repository.importPayslip(bytes, password, filename)
        if (result.isSuccess) {
            handleSuccessfulImport(result.getOrThrow(), before)
        } else {
            val rawMessage = result.exceptionOrNull()?.message.orEmpty()
            val errorMessage =
                if (isPasswordError(rawMessage)) {
                    ImportStrings.errIncorrectPassword
                } else {
                    resolveFriendlyError(rawMessage)
                }
            _uiState.update {
                (it.importUiState as? ImportUiState.PasswordRequired)?.let { req ->
                    it.copy(importUiState = req.copy(isDecrypting = false, errorMessage = errorMessage))
                } ?: it
            }
        }
    }
}

fun PayslipViewModel.onImportPasswordChanged(password: String) {
    _uiState.update { state ->
        (state.importUiState as? ImportUiState.PasswordRequired)?.let { req ->
            state.copy(importUiState = req.copy(passwordInput = password, errorMessage = null))
        } ?: state
    }
}

fun PayslipViewModel.onToggleImportPasswordVisibility() {
    _uiState.update { state ->
        (state.importUiState as? ImportUiState.PasswordRequired)?.let { req ->
            state.copy(importUiState = req.copy(isPasswordVisible = !req.isPasswordVisible))
        } ?: state
    }
}

fun PayslipViewModel.startImport() {
    pendingImportPdfBytes = null
    pendingImportFilename = null
    _uiState.update { it.copy(importUiState = ImportUiState.Idle, importError = null) }
}

fun PayslipViewModel.onDismissImport() = startImport()

/** [before] is what was stored before the import: afterwards the list may already hold the month, which would then never count as new. */
private suspend fun PayslipViewModel.handleSuccessfulImport(
    parsed: ParsedPayslip,
    before: StoredPayslips,
) {
    pendingImportPdfBytes = null
    pendingImportFilename = null
    lastImportWasNewPayslip = before.isLoaded && before.payslips.none { it.dateStr == parsed.dateStr }
    showImported(parsed)
    _uiState.update { it.copy(importUiState = ImportUiState.Success(parsed)) }
}

/** Audits a payslip that was just saved, then chooses its month. */
internal suspend fun PayslipViewModel.showImported(parsed: ParsedPayslip) {
    auditHistory.auditImported(parsed)
    payslipStore.showImported(parsed.dateStr)
}

/**
 * Called from the UI once the import-success state has actually rendered (not synchronously from
 * the import handler), so the native review prompt never stacks on the import dialog's own
 * transition. Both gates run before touching [RatingPromptManager.onCleanParseSuccess] so neither a
 * duplicate re-import nor a dirty parse ever counts toward the clean-success tally.
 */
internal fun PayslipViewModel.maybePromptForRating(parsed: ParsedPayslip) {
    if (!lastImportWasNewPayslip || parsed.needsReview) return
    if (ratingPromptManager.onCleanParseSuccess()) {
        reviewRequester()
    }
}

private fun resolveFriendlyError(rawMessage: String): String {
    return when {
        rawMessage.contains("UNRECOGNIZED_GRAMMAR") || rawMessage.contains("PdfPreFlightValidationFailed") ->
            AppStrings.errorUnrecognizedPdf
        rawMessage.contains("NO_TEXT_TOKENS") ->
            AppStrings.errorZeroTokensDesc
        rawMessage.isNotBlank() && !rawMessage.contains("Exception") && !rawMessage.contains(":") ->
            rawMessage
        else ->
            AppStrings.errorUnrecognizedPdf
    }
}
