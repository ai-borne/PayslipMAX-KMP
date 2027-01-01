package com.payslipmax.pdfparser.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.payslipmax.pdfparser.domain.EntryCategory
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.domain.SingleCorrection
import com.payslipmax.pdfparser.ui.components.detailScreenSafeArea
import com.payslipmax.pdfparser.ui.theme.AppDimensions
import com.payslipmax.pdfparser.ui.theme.AppStrings

@Composable
fun PayslipReplicaScreen(
    payslip: ParsedPayslip,
    onBackClick: () -> Unit,
    onViewPdfClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onCorrectField: (SingleCorrection) -> Unit = {},
    isEditModeActive: Boolean = false,
    draftCorrections: Map<String, SingleCorrection> = emptyMap(),
    isSavingDraft: Boolean = false,
    correctionFailure: String? = null,
    onStartEditing: () -> Unit = {},
    onUpdateDraft: (SingleCorrection) -> Unit = {},
    onDeleteDraft: (fieldKey: String, codeHead: String, category: EntryCategory, originalAmount: Double?) -> Unit = { _, _, _, _ -> },
    onSaveSession: () -> Unit = {},
    onCancelSession: () -> Unit = {},
    profileName: String = "",
    profileCda: String = "",
    profilePan: String = "",
    leaveSection: (@Composable () -> Unit)? = null,
) {
    var activeGlossaryItem by remember { mutableStateOf<Pair<String, String>?>(null) }
    val isBannerShown = isEditModeActive || correctionFailure != null

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .detailScreenSafeArea()
                    .verticalScroll(rememberScrollState())
                    .padding(AppDimensions.PaddingMedium)
                    .then(if (isBannerShown) Modifier.padding(bottom = AppDimensions.BannerClearance) else Modifier),
        ) {
            ReplicaSections(
                payslip, onBackClick, onViewPdfClick, onCorrectField, isEditModeActive, draftCorrections, onStartEditing, onUpdateDraft, onDeleteDraft,
                onCancelSession, Triple(profileName, profileCda, profilePan), leaveSection,
                onItemClick = { code, desc -> activeGlossaryItem = code to desc },
            )
        }

        if (isBannerShown) {
            CorrectionBanner(isEditModeActive, draftCorrections.size, isSavingDraft, correctionFailure, onCancelSession, onSaveSession)
        }

        activeGlossaryItem?.let { (code, desc) ->
            GlossaryDialog(code = code, desc = desc, onDismiss = { activeGlossaryItem = null })
        }
    }
}

@Composable
private fun GlossaryDialog(
    code: String,
    desc: String,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = code, fontWeight = FontWeight.Bold) },
        text = { Text(text = desc, style = MaterialTheme.typography.bodyLarge) },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = AppStrings.glossaryUnderstood)
            }
        },
    )
}
