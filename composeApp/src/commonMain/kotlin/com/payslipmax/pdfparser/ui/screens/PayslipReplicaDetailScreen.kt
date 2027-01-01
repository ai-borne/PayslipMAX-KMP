package com.payslipmax.pdfparser.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import com.payslipmax.pdfparser.Screen
import com.payslipmax.pdfparser.ui.PayslipViewModel
import com.payslipmax.pdfparser.ui.corrections.CorrectionSessionViewModel
import com.payslipmax.pdfparser.ui.selectHistoryDetailPayslip
import com.payslipmax.pdfparser.ui.settings.PreferencesViewModel
import com.payslipmax.pdfparser.ui.theme.CorrectionStrings
import org.koin.compose.koinInject

/**
 * Self-contained History payslip detail: resolves its own payslip from
 * [PayslipUiState.historyDetailPayslipId][com.payslipmax.pdfparser.ui.PayslipUiState] so Android
 * (inline push) and iOS (native VC) construct it identically with just [viewModel] + [onBack].
 * The edits are [CorrectionSessionViewModel]'s. This page never ends them because it goes off the screen: a dark-mode switch does that too
 * (see [com.payslipmax.pdfparser.ui.corrections.EndCorrectionsWithThePayslipPage]).
 * [onOpenPdf] receives the original's bytes, fetched once here; [onNavigateTo] pushes a detail on top (the Leave bank teaser).
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PayslipReplicaDetailScreen(
    viewModel: PayslipViewModel,
    onBack: () -> Unit,
    onOpenPdf: (pdfBytes: ByteArray, filename: String) -> Unit = { _, _ -> },
    onNavigateTo: (Screen) -> Unit = {},
    modifier: Modifier = Modifier,
    preferences: PreferencesViewModel = koinInject(),
    corrections: CorrectionSessionViewModel = koinInject(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val stored by viewModel.storedPayslips.collectAsState()
    val profile by preferences.uiState.collectAsState()
    val correcting by corrections.uiState.collectAsState()
    // A dark-mode switch builds a new PayslipViewModel, which has forgotten the page's id. The edits know their month and give it back; P9 moves the id.
    val month = uiState.historyDetailPayslipId ?: correcting.session?.month
    LaunchedEffect(month) { if (month != null && uiState.historyDetailPayslipId == null) viewModel.selectHistoryDetailPayslip(month) }
    val payslip = stored.payslips.find { it.dateStr == month }

    if (payslip == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    val session = correcting.editing(payslip.dateStr)
    val handleBack = { if (session != null) corrections.cancel() else onBack() }
    @Suppress("DEPRECATION")
    BackHandler(enabled = true) { handleBack() }

    PayslipReplicaScreen(
        payslip = payslip,
        onBackClick = handleBack,
        onViewPdfClick = { viewModel.getPayslipPdf(it) { bytes -> if (bytes != null) onOpenPdf(bytes, payslip.file) } },
        modifier = modifier,
        onCorrectField = { corrections.fixOneField(payslip.dateStr, it) },
        isEditModeActive = session != null,
        draftCorrections = session?.drafts.orEmpty(),
        isSavingDraft = session?.isSaving == true,
        correctionFailure = if (session?.hasSaveFailed == true) CorrectionStrings.saveFailed else CorrectionStrings.openingFailed.takeIf { correcting.hasOpeningFailed },
        onStartEditing = { corrections.start(payslip.dateStr) },
        onUpdateDraft = corrections::edit,
        onDeleteDraft = corrections::delete,
        onSaveSession = corrections::save,
        onCancelSession = corrections::cancel,
        profileName = profile.profileName,
        profileCda = profile.profileCdaNumber,
        profilePan = profile.profilePanNumber,
        leaveSection = payslipLeaveTable(payslip)?.let { table -> { PayslipLeaveSection(viewModel, table, session != null, onNavigateTo) } },
    )
}
