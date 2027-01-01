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
    val expandedHistoryYears: Set<Int> = emptySet(),
    val lastKnownHistoryYear: Int? = null,
    val historyScrollIndex: Int = 0,
    val historyScrollOffset: Int = 0,
    val insightsScrollIndex: Int = 0,
    val insightsScrollOffset: Int = 0,
    val dashboardScrollValue: Int = 0,
    val settingsScrollValue: Int = 0,
    val isEditModeActive: Boolean = false,
    val draftCorrections: Map<String, SingleCorrection> = emptyMap(),
    val historyDetailPayslipId: String? = null,
    val appIntegrityStatus: AppIntegrityStatus = AppIntegrityStatus.Valid,
)
