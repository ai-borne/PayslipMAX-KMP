package com.payslipmax.pdfparser.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.payslipmax.pdfparser.database.RepresentationDraftEntity
import com.payslipmax.pdfparser.repository.LetterShare
import com.payslipmax.pdfparser.ui.*
import com.payslipmax.pdfparser.ui.components.ScreenBackHeader
import com.payslipmax.pdfparser.ui.components.detailScreenSafeArea
import com.payslipmax.pdfparser.ui.platform.rememberClipboardCopier
import com.payslipmax.pdfparser.ui.representation.RepresentationViewModel
import com.payslipmax.pdfparser.ui.theme.AppDimensions
import com.payslipmax.pdfparser.ui.theme.AppStrings
import com.payslipmax.pdfparser.ui.theme.AppStringsPremium
import com.payslipmax.pdfparser.utils.shareText
import org.koin.compose.koinInject

/**
 * The letters come from [representationViewModel]; [viewModel] answers only the Premium check on PDF export and the upgrade sheet.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun RepresentationScreen(
    viewModel: PayslipViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onUnsavedStateChanged: (Boolean) -> Unit = {},
    representationViewModel: RepresentationViewModel = koinInject(),
    letterShare: LetterShare = koinInject(),
) {
    val drafts by representationViewModel.drafts.collectAsState()
    var selectedDraft by remember { mutableStateOf<RepresentationDraftEntity?>(null) }
    var editedBody by remember { mutableStateOf("") }
    var showUpgradeSheet by remember { mutableStateOf(false) }
    var hasShareFailed by remember { mutableStateOf(false) }
    val onExportPdf = rememberGatedPdfExport(viewModel, letterShare, onLocked = { showUpgradeSheet = true }, onShared = { hasShareFailed = !it })

    // Nested handler: while a draft is open, back closes it and returns to the list (mirrors the
    // editor's Cancel button). Disabled at the list level, so App.kt's handler pops the screen.
    @Suppress("DEPRECATION")
    BackHandler(enabled = selectedDraft != null) { selectedDraft = null }
    LaunchedEffect(selectedDraft) { onUnsavedStateChanged(selectedDraft != null) }

    if (showUpgradeSheet) PayslipUpgradeSheet(viewModel, onDismiss = { showUpgradeSheet = false })

    Box(modifier = modifier.letterPage().detailScreenSafeArea().padding(AppDimensions.PaddingMedium)) {
        RepresentationContent(
            drafts = drafts,
            selectedDraft = selectedDraft,
            editedBody = editedBody,
            onBodyChange = { editedBody = it },
            onSave = { draft ->
                representationViewModel.updateDraft(draft.copy(bodyText = editedBody))
                selectedDraft = null
            },
            onCancel = { selectedDraft = null },
            onBack = onBack,
            onSelect = {
                selectedDraft = it
                editedBody = it.bodyText
            },
            onExportPdf = onExportPdf,
            hasShareFailed = hasShareFailed,
        )
    }
}

@Composable
private fun Modifier.letterPage(): Modifier = fillMaxSize().background(MaterialTheme.colorScheme.background)

/** Internal (not private) so a UI test can exercise the drafted-representation-gating path directly, without a [PayslipViewModel]. */
@Composable
internal fun RepresentationDraftList(
    drafts: List<RepresentationDraftEntity>,
    onBack: () -> Unit,
    onSelect: (RepresentationDraftEntity) -> Unit,
    onExportPdf: (RepresentationDraftEntity) -> Unit,
    hasShareFailed: Boolean = false,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        ScreenBackHeader(title = AppStringsPremium.representationTitle, subtitle = AppStringsPremium.representationSubtitle, onBack = onBack)
        if (hasShareFailed) StatusMessage(BackupStatus(AppStringsPremium.representationShareFailed, isSuccess = false))
        Spacer(modifier = Modifier.height(AppDimensions.SpacingMedium))
        if (drafts.isEmpty()) {
            RepresentationEmptyState()
        } else {
            RepresentationList(drafts = drafts, onSelect = onSelect, onExportPdf = onExportPdf)
        }
    }
}

@Composable
private fun RepresentationEmptyState(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = AppStringsPremium.representationDraftsEmpty,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(AppDimensions.PaddingLarge),
        )
    }
}

@Composable
private fun RepresentationList(
    drafts: List<RepresentationDraftEntity>,
    onSelect: (RepresentationDraftEntity) -> Unit,
    onExportPdf: (RepresentationDraftEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(AppDimensions.SpacingMedium),
    ) {
        items(items = drafts, key = { it.id }, contentType = { "representation_draft" }) { draft ->
            RepresentationCardItem(draft = draft, onSelect = onSelect, onExportPdf = onExportPdf)
        }
    }
}

@Composable
private fun RepresentationCardItem(
    draft: RepresentationDraftEntity,
    onSelect: (RepresentationDraftEntity) -> Unit,
    onExportPdf: (RepresentationDraftEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppDimensions.CornerRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(AppDimensions.BorderThin, MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
    ) {
        Column(modifier = Modifier.padding(AppDimensions.PaddingMedium)) {
            Text(
                text = draft.subject,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(AppDimensions.SpacingSmall))
            Text(
                text = "${AppStringsPremium.representationMonthLabel} ${draft.disputeMonth} | ${AppStringsPremium.representationRecipientPcda}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(AppDimensions.SpacingMedium))
            RepresentationActionsRow(draft = draft, onSelect = onSelect, onExportPdf = onExportPdf)
        }
    }
}

@Composable
private fun RepresentationActionsRow(
    draft: RepresentationDraftEntity,
    onSelect: (RepresentationDraftEntity) -> Unit,
    onExportPdf: (RepresentationDraftEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val copyToClipboard = rememberClipboardCopier()
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppDimensions.SpacingSmall),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpacingSmall),
        ) {
            Button(
                onClick = { onSelect(draft) },
                modifier = Modifier.weight(1f),
            ) {
                Text(AppStringsPremium.representationEditBtn)
            }
            OutlinedButton(
                onClick = { onExportPdf(draft) },
                modifier = Modifier.weight(1f),
            ) {
                Text(AppStringsPremium.representationExportPdfBtn)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpacingSmall),
        ) {
            OutlinedButton(
                onClick = { copyToClipboard(draft.bodyText) },
                modifier = Modifier.weight(1f),
            ) {
                Text(AppStringsPremium.representationCopyBtn)
            }
            OutlinedButton(
                onClick = { shareText(draft.bodyText, draft.subject) },
                modifier = Modifier.weight(1f),
            ) {
                Text(AppStringsPremium.representationShareBtn)
            }
        }
    }
}

@Composable
internal fun RepresentationEditor(
    draft: RepresentationDraftEntity,
    editedBody: String,
    onBodyChange: (String) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(AppDimensions.SpacingMedium),
    ) {
        Text(
            text = "${AppStringsPremium.representationEditDraftTitle} ${draft.disputeType}",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        OutlinedTextField(
            value = editedBody,
            onValueChange = onBodyChange,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
            textStyle = MaterialTheme.typography.bodySmall,
            shape = RoundedCornerShape(AppDimensions.CornerRadius),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpacingMedium),
        ) {
            Button(
                onClick = onSave,
                modifier = Modifier.weight(1f),
            ) {
                Text(AppStringsPremium.representationSaveBtn)
            }
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f),
            ) {
                Text(AppStrings.btnCancel)
            }
        }
    }
}
