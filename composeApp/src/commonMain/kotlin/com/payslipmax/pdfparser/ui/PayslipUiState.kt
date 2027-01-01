package com.payslipmax.pdfparser.ui

import com.payslipmax.pdfparser.domain.*
import com.payslipmax.pdfparser.insights.OptimizationResult

data class PayslipUiState(
    val payslips: List<ParsedPayslip> = emptyList(),
    val selectedPayslip: ParsedPayslip? = null,
    val taxOptimizationResult: OptimizationResult? = null,
    val isLoading: Boolean = true,
    val error: String? = null,
    val importError: String? = null,
    val importUiState: ImportUiState = ImportUiState.Idle,
    val isPremiumEnabled: Boolean = false,
    val isLockEnabled: Boolean = false,
    val appPinHash: String = "",
    val isAppLocked: Boolean = false,
    val isDownloadingModel: Boolean = false,
    val isWaitingForWifi: Boolean = false,
    val modelDownloadProgress: Float = 0f,
    val modelDownloadError: String? = null,
    val isModelBannerDismissed: Boolean = false,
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
