package com.payslipmax.pdfparser.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.payslipmax.pdfparser.ui.theme.AppDimensions
import com.payslipmax.pdfparser.ui.theme.AppStrings

/** The card at the foot of the payslip page: how many edits there are with Discard and Apply while editing, and [failure], a fixed line, if any. */
@Composable
internal fun BoxScope.CorrectionBanner(
    isEditing: Boolean,
    draftCount: Int,
    isSaving: Boolean,
    failure: String?,
    onDiscard: () -> Unit,
    onApply: () -> Unit,
) {
    Card(
        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(AppDimensions.PaddingMedium),
        elevation = CardDefaults.cardElevation(defaultElevation = AppDimensions.CardElevation),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(AppDimensions.PaddingMedium)) {
            if (failure != null) {
                Text(
                    text = failure,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            if (isEditing) DraftActions(draftCount, isSaving, onDiscard, onApply)
        }
    }
}

@Composable
private fun DraftActions(
    draftCount: Int,
    isSaving: Boolean,
    onDiscard: () -> Unit,
    onApply: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "${AppStrings.correctionSessionActivePrefix} ($draftCount)",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onDiscard, enabled = !isSaving) {
                Text(text = AppStrings.correctionSessionDiscard, color = MaterialTheme.colorScheme.error, maxLines = 1, softWrap = false)
            }
            Spacer(modifier = Modifier.width(AppDimensions.SpacingSmall))
            Button(onClick = onApply, enabled = !isSaving) {
                Text(text = AppStrings.correctionSessionApply, maxLines = 1, softWrap = false)
            }
        }
    }
}
