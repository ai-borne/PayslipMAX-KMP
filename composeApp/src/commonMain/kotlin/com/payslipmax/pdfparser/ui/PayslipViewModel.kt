package com.payslipmax.pdfparser.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.insights.WealthOptimizationEngine
import com.payslipmax.pdfparser.rating.RatingPromptManager
import com.payslipmax.pdfparser.rating.requestReview
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.AuditHistoryUpdater
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.repository.PayslipStore
import com.payslipmax.pdfparser.repository.StoredDataGate
import com.payslipmax.pdfparser.repository.StoredPayslips
import com.payslipmax.pdfparser.telemetry.recordPdfImportFailure
import com.payslipmax.pdfparser.ui.theme.AppStrings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class PayslipViewModel(
    internal val repository: PayslipRepository,
    internal val settingsStore: AppSettingsStore,
    internal val payslipStore: PayslipStore,
    internal val auditHistory: AuditHistoryUpdater,
    internal val gate: StoredDataGate,
    wipes: StateFlow<Int>,
    internal val financialIntelligenceRepository: com.payslipmax.pdfparser.repository.FinancialIntelligenceRepository? = null,
    internal val appIntegrityChecker: com.payslipmax.pdfparser.domain.AppIntegrityChecker = com.payslipmax.pdfparser.domain.provideAppIntegrityChecker(),
    internal val ratingPromptManager: RatingPromptManager = RatingPromptManager(),
    internal var reviewRequester: () -> Unit = ::requestReview,
    internal val crashReporter: com.payslipmax.pdfparser.telemetry.CrashReporter = com.payslipmax.pdfparser.telemetry.provideCrashReporter(),
) : ViewModel() {
    internal val _uiState = MutableStateFlow(PayslipUiState())
    val uiState: StateFlow<PayslipUiState> = _uiState.asStateFlow()

    /** Null until the ledger has been read, for a moment at most ([neverLate]): a list drawn without it would move when it arrives. */
    val ledgerRecords: StateFlow<List<com.payslipmax.pdfparser.database.LedgerRecordEntity>?> =
        financialIntelligenceRepository?.getAllLedgerRecords()?.neverLate(otherwise = { ledgerRecords.value.orEmpty() })
            ?.stateIn(viewModelScope, whileWatched(wipes), null) ?: MutableStateFlow(emptyList())

    /** The payslips and the chosen month, for the screens to read. [PayslipStore] owns them; nothing here keeps a copy (docs/Plan/17 P7). */
    val storedPayslips: StateFlow<StoredPayslips> = payslipStore.state

    /** The tax figures of the chosen month, with the month they belong to, so a screen never names one month above another's figures. */
    val taxPlan: StateFlow<TaxPlan?> =
        storedPayslips.map { it.payslips to it.selected }.distinctUntilChanged()
            .map { (payslips, selected) -> selected?.let { TaxPlan(it, WealthOptimizationEngine.analyzeLedger(payslips, it)) } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // SSOT for every Leave Bank surface (docs/Plan/11_LeaveBank_PhasePlan.md): derived once from the payslip list.
    // Surfaces also check isLeaveBankEnabled().
    val leaveBankSummary: StateFlow<com.payslipmax.pdfparser.insights.LeaveBankSummary?> =
        storedPayslips.map { it.payslips }.distinctUntilChanged().map { com.payslipmax.pdfparser.insights.LeaveBankCalculator.summarize(it) }
            .stateIn(viewModelScope, whileWatched(wipes), null)

    // Temporary in-memory cache for the active import session; cleared immediately on dismiss or success.
    internal var pendingImportPdfBytes: ByteArray? = null
    internal var pendingImportFilename: String? = null

    // Set by handleSuccessfulImport: whether the most recent successful import added a genuinely
    // new payslip (vs. a duplicate re-import of an existing dateStr). Gates the rating prompt so a
    // duplicate import never counts as a fresh "positive moment".
    internal var lastImportWasNewPayslip: Boolean = false

    init {
        verifyAppIntegrity()
        observeSettings()
    }

    /** The app lock, until P12. Every value comes from the database, so the first one may decide whether the app starts locked. */
    private fun observeSettings() {
        var isFirstSettingsLoad = true
        viewModelScope.launch {
            settingsStore.settings.collect { settings ->
                val isFirst = isFirstSettingsLoad
                isFirstSettingsLoad = false
                _uiState.update {
                    it.copy(
                        isLockEnabled = settings.isLockEnabled,
                        appPinHash = settings.appPinHash,
                        isAppLocked = settings.isLockEnabled && (isFirst || it.isAppLocked),
                        isLockSettingRead = true,
                    )
                }
            }
        }
    }

    fun selectPayslip(payslip: ParsedPayslip) = payslipStore.select(payslip.dateStr)

    fun getAvailableYears(): List<Int> = storedPayslips.value.payslips.map { it.year }.distinct().sortedDescending()

    fun getMonthsForYear(year: Int): List<ParsedPayslip> = storedPayslips.value.payslips.filter { it.year == year }.sortedByDescending { it.monthNum }

    fun selectByYearMonth(
        year: Int,
        monthNum: Int,
    ) {
        storedPayslips.value.payslips.find { it.year == year && it.monthNum == monthNum }?.let { selectPayslip(it) }
    }

    /** Every import runs in the gate, its audit included, so that a wipe never meets a half-stored payslip. */
    internal fun launchImport(import: suspend () -> Unit) {
        viewModelScope.launch { gate.job(import) }
    }

    fun importPayslip(
        pdfBytes: ByteArray,
        password: String,
        filename: String,
    ) {
        launchImport {
            _uiState.update { it.copy(isLoading = true, importError = null) }
            val result = repository.importPayslip(pdfBytes, password, filename)
            if (result.isSuccess) {
                result.getOrNull()?.let { showImported(it) }
                _uiState.update { it.copy(isLoading = false) }
            } else {
                val error = result.exceptionOrNull()
                val rawMessage = error?.message ?: ""
                // The failure's type only (docs/Plan/14a P10): its message can quote the file, and the sanitized report just below carries the rest.
                com.payslipmax.pdfparser.logging.Logger.e("PayslipViewModel", "importPayslip failed: ${error?.let { it::class.simpleName }}")
                if (error != null && !rawMessage.contains("PASSWORD_PROTECTED") && !rawMessage.contains("InvalidPasswordException")) {
                    // The type, one of the parser's fixed codes and the file's size only: the message can quote the file (docs/Plan/14a P10).
                    crashReporter.recordPdfImportFailure(error, pdfBytes.size)
                }
                val friendlyError =
                    when {
                        rawMessage.contains("UNRECOGNIZED_GRAMMAR") || rawMessage.contains("PdfPreFlightValidationFailed") ->
                            AppStrings.errorUnrecognizedPdf
                        rawMessage.contains("PASSWORD_PROTECTED") ->
                            AppStrings.errorEncryptedPdfDesc
                        rawMessage.contains("NO_TEXT_TOKENS") ->
                            AppStrings.errorZeroTokensDesc
                        rawMessage.isNotBlank() && !rawMessage.contains("Exception") && !rawMessage.contains(":") ->
                            rawMessage
                        else ->
                            AppStrings.errorUnrecognizedPdf
                    }
                _uiState.update { state ->
                    state.copy(
                        importError = friendlyError,
                        isLoading = false,
                    )
                }
            }
        }
    }

    fun deletePayslip(dateStr: String) {
        viewModelScope.launch { repository.deletePayslip(dateStr) }
    }

    fun getPayslipPdf(
        dateStr: String,
        onResult: (ByteArray?) -> Unit,
    ) {
        viewModelScope.launch {
            val pdfBytes = repository.getPayslipPdf(dateStr)
            onResult(pdfBytes)
        }
    }
}
