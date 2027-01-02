package com.payslipmax.pdfparser.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.payslipmax.pdfparser.database.LedgerRecordEntity
import com.payslipmax.pdfparser.domain.*
import com.payslipmax.pdfparser.repository.StoredPayslips
import com.payslipmax.pdfparser.ui.*
import com.payslipmax.pdfparser.ui.history.HistoryUiState
import com.payslipmax.pdfparser.ui.history.HistoryViewModel
import com.payslipmax.pdfparser.ui.theme.HistoryShareStrings
import com.payslipmax.pdfparser.utils.shareText
import org.koin.compose.koinInject

@Composable
fun HistoryScreen(
    viewModel: PayslipViewModel,
    onOpenPdf: (pdfBytes: ByteArray, filename: String) -> Unit,
    onNavigateToInsights: () -> Unit,
    onOpenPayslipDetail: (ParsedPayslip) -> Unit = {},
    // The platform share sheet. Tests replace it; there is deliberately no no-op default, which is how Share Summary went unconnected.
    onShareText: (text: String, title: String) -> Unit = ::shareText,
    modifier: Modifier = Modifier,
    history: HistoryViewModel = koinInject(),
    listState: LazyListState = rememberLazyListState(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val stored by viewModel.storedPayslips.collectAsState()
    val ledgerRecords by viewModel.ledgerRecords.collectAsState()
    val opened by history.uiState.collectAsState()
    var activeActionPayslip by remember { mutableStateOf<ParsedPayslip?>(null) }
    var pendingDeletePayslip by remember { mutableStateOf<ParsedPayslip?>(null) }

    HistoryMainView(
        isLoading = if (stored.payslips.isEmpty()) uiState.isLoading || !stored.isLoaded else !canKeepItsPlace(opened, ledgerRecords),
        stored = stored,
        ledgerRecords = ledgerRecords.orEmpty(),
        activeActionPayslip = activeActionPayslip,
        pendingDeletePayslip = pendingDeletePayslip,
        onSelectDetail = {
            history.openPayslip(it.dateStr)
            onOpenPayslipDetail(it)
        },
        onOpenOriginal = { openOriginal(viewModel, it, onOpenPdf) },
        onLongPress = { activeActionPayslip = it },
        onSwipeDelete = { pendingDeletePayslip = it },
        onSharePayslip = { onShareText(HistoryShareSummary.text(it), HistoryShareStrings.chooserTitle) },
        onDismissAction = { activeActionPayslip = null },
        onDeleteRequest = {
            pendingDeletePayslip = activeActionPayslip
            activeActionPayslip = null
        },
        onConfirmDelete = { payslip ->
            viewModel.deletePayslip(payslip.dateStr)
            pendingDeletePayslip = null
        },
        onDismissDelete = { pendingDeletePayslip = null },
        expandedYears = opened.openYears,
        onToggleYear = history::toggleYear,
        listState = listState,
        onNavigateToInsights = onNavigateToInsights,
        modifier = modifier,
    )
}

/** The list is drawn only once its years and the ledger are known: one that grows a moment later loses the officer's place. */
private fun canKeepItsPlace(
    opened: HistoryUiState,
    ledgerRecords: List<LedgerRecordEntity>?,
) = opened.areYearsKnown && ledgerRecords != null

private fun openOriginal(
    viewModel: PayslipViewModel,
    payslip: ParsedPayslip,
    onOpenPdf: (pdfBytes: ByteArray, filename: String) -> Unit,
) = viewModel.getPayslipPdf(payslip.dateStr) { bytes -> if (bytes != null) onOpenPdf(bytes, payslip.file) }

@Composable
private fun HistoryMainView(
    isLoading: Boolean,
    stored: StoredPayslips,
    ledgerRecords: List<LedgerRecordEntity>,
    activeActionPayslip: ParsedPayslip?,
    pendingDeletePayslip: ParsedPayslip?,
    onSelectDetail: (ParsedPayslip) -> Unit,
    onOpenOriginal: (ParsedPayslip) -> Unit,
    onLongPress: (ParsedPayslip) -> Unit,
    onSwipeDelete: (ParsedPayslip) -> Unit,
    onSharePayslip: (ParsedPayslip) -> Unit,
    onDismissAction: () -> Unit,
    onDeleteRequest: () -> Unit,
    onConfirmDelete: (ParsedPayslip) -> Unit,
    onDismissDelete: () -> Unit,
    onNavigateToInsights: () -> Unit,
    expandedYears: Set<Int>,
    onToggleYear: (Int) -> Unit,
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    HistoryListContainer(
        payslips = stored.payslips,
        ledgerRecords = ledgerRecords,
        isLoading = isLoading,
        onPayslipClick = onSelectDetail,
        onLongPress = onLongPress,
        onSwipeDelete = onSwipeDelete,
        onNavigateToInsights = onNavigateToInsights,
        expandedYears = expandedYears,
        onToggleYear = onToggleYear,
        listState = listState,
        modifier = modifier,
    )
    HistoryOverlays(
        activeActionPayslip = activeActionPayslip,
        pendingDeletePayslip = pendingDeletePayslip,
        onDismissAction = onDismissAction,
        onViewReplica = { activeActionPayslip?.let(onSelectDetail) },
        onViewOriginal = { activeActionPayslip?.let(onOpenOriginal) },
        onShareSummary = { activeActionPayslip?.let(onSharePayslip) },
        onDeleteRequest = onDeleteRequest,
        onConfirmDelete = { pendingDeletePayslip?.let(onConfirmDelete) },
        onDismissDelete = onDismissDelete,
    )
}

@Composable
private fun HistoryOverlays(
    activeActionPayslip: ParsedPayslip?,
    pendingDeletePayslip: ParsedPayslip?,
    onDismissAction: () -> Unit,
    onViewReplica: () -> Unit,
    onViewOriginal: () -> Unit,
    onShareSummary: () -> Unit,
    onDeleteRequest: () -> Unit,
    onConfirmDelete: () -> Unit,
    onDismissDelete: () -> Unit,
) {
    activeActionPayslip?.let { payslip ->
        HistoryActionBottomSheet(
            payslip = payslip,
            onDismissRequest = onDismissAction,
            onViewReplica = onViewReplica,
            onViewOriginal = onViewOriginal,
            onShareSummary = onShareSummary,
            onDelete = onDeleteRequest,
        )
    }

    pendingDeletePayslip?.let { payslip ->
        HistoryDeleteConfirmationDialog(
            onConfirm = onConfirmDelete,
            onDismiss = onDismissDelete,
        )
    }
}
