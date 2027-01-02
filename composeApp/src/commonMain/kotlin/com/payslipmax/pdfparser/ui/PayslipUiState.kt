package com.payslipmax.pdfparser.ui

import com.payslipmax.pdfparser.domain.*

data class PayslipUiState(
    /** A job the user started is running. Whether the payslips have been read is the payslip store's to say. */
    val isLoading: Boolean = false,
    val error: String? = null,
    val importError: String? = null,
    val importUiState: ImportUiState = ImportUiState.Idle,
    val isPremiumEnabled: Boolean = false,
    val isLockEnabled: Boolean = false,
    val appPinHash: String = "",
    val isAppLocked: Boolean = false,
    /** False until the database has said whether the app is locked; until then no payslip may be shown. */
    val isLockSettingRead: Boolean = false,
    val appIntegrityStatus: AppIntegrityStatus = AppIntegrityStatus.Valid,
)
