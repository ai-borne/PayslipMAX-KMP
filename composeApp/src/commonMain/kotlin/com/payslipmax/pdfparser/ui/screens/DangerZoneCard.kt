package com.payslipmax.pdfparser.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.payslipmax.pdfparser.repository.WipeResult
import com.payslipmax.pdfparser.ui.datatools.WipeUiState
import com.payslipmax.pdfparser.ui.datatools.WipeViewModel
import com.payslipmax.pdfparser.ui.theme.AppDimensions
import com.payslipmax.pdfparser.ui.theme.AppStrings
import com.payslipmax.pdfparser.ui.theme.DataToolsStrings
import org.koin.compose.koinInject

/** The row, and its dialog while the officer has asked for it or the wipe has something to tell: it may have ended while Settings was closed. */
@Composable
fun DangerZoneCard(
    modifier: Modifier = Modifier,
    wipe: WipeViewModel = koinInject(),
) {
    val state by wipe.state.collectAsState()
    var isAsking by remember { mutableStateOf(false) }

    SettingsRow(
        icon = "⚠️",
        title = DataToolsStrings.wipeRow,
        subtitle = DataToolsStrings.wipeSubtitle,
        titleColor = MaterialTheme.colorScheme.error,
        onClick = { isAsking = true },
        modifier = modifier,
    )

    if (isAsking || state !is WipeUiState.Idle) {
        WipeDialog(
            state = state,
            onWipe = wipe::wipe,
            onClose = {
                isAsking = false
                wipe.dismiss()
            },
        )
    }
}

@Composable
private fun WipeDialog(
    state: WipeUiState,
    onWipe: () -> Unit,
    onClose: () -> Unit,
) {
    val isRunning = state is WipeUiState.Running
    val result = (state as? WipeUiState.Ended)?.result
    // The data is gone and nothing is left to try again: only to be acknowledged.
    val isOver = result == WipeResult.DONE || result == WipeResult.COPY_KEPT

    AlertDialog(
        onDismissRequest = { if (!isRunning) onClose() },
        title = { Text(DataToolsStrings.wipeTitle) },
        text = {
            when {
                isRunning -> WipeProgress()
                result != null -> StatusMessage(BackupStatus(result.line(), isSuccess = result == WipeResult.DONE))
                else -> WipeQuestion()
            }
        },
        confirmButton = {
            if (isOver) {
                TextButton(onClick = onClose) { Text(DataToolsStrings.wipeDoneButton) }
            } else {
                TextButton(
                    onClick = onWipe,
                    enabled = !isRunning,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(DataToolsStrings.wipeButton) }
            }
        },
        dismissButton = {
            if (!isOver) TextButton(onClick = onClose, enabled = !isRunning) { Text(AppStrings.btnCancel) }
        },
    )
}

@Composable
private fun WipeQuestion() {
    Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpacingSmall)) {
        Text(DataToolsStrings.wipeDeletedHeading, fontWeight = FontWeight.Bold)
        DataToolsStrings.wipeDeleted.forEach { Text("• $it") }
        Text(DataToolsStrings.wipeKeptHeading, fontWeight = FontWeight.Bold)
        Text(DataToolsStrings.wipeKept)
        Text(DataToolsStrings.wipeNoWayBack)
    }
}

@Composable
private fun WipeProgress() {
    Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpacingSmall)) {
        Text(DataToolsStrings.wipeRunning)
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }
}

private fun WipeResult.line(): String =
    when (this) {
        WipeResult.DONE -> DataToolsStrings.wipeDone
        WipeResult.BUSY -> DataToolsStrings.wipeBusy
        WipeResult.NOTHING_DELETED -> DataToolsStrings.wipeNothingDeleted
        WipeResult.PIN_KEPT -> DataToolsStrings.wipePinKept
        WipeResult.COPY_KEPT -> DataToolsStrings.wipeCopyKept
    }
