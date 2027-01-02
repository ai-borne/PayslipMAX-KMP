@file:OptIn(ExperimentalMaterial3Api::class)

package com.payslipmax.pdfparser.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import com.payslipmax.pdfparser.ui.components.dismissKeyboardOnTapOutside
import com.payslipmax.pdfparser.ui.datatools.ReparseUiState
import com.payslipmax.pdfparser.ui.datatools.ReparseViewModel
import com.payslipmax.pdfparser.ui.theme.AppDimensions
import com.payslipmax.pdfparser.ui.theme.AppStrings
import com.payslipmax.pdfparser.ui.theme.DataToolsStrings
import org.koin.compose.koinInject

const val ReparsePasswordFieldTestTag = "reparse_password_field"

/** The row, and its dialog while the officer has asked for it or a run has something to tell: the screen may have been built anew meanwhile. */
@Composable
fun ReparseAllCard(
    modifier: Modifier = Modifier,
    reparse: ReparseViewModel = koinInject(),
) {
    val state by reparse.state.collectAsState()
    var isAsking by remember { mutableStateOf(false) }

    SettingsRow(
        icon = "🔄",
        title = DataToolsStrings.reparseRow,
        subtitle = DataToolsStrings.reparseSubtitle,
        onClick = { isAsking = true },
        modifier = modifier,
    )

    if (isAsking || state !is ReparseUiState.Idle) {
        ReparseAllDialog(
            state = state,
            onReparse = reparse::reparse,
            onDismiss = {
                isAsking = false
                reparse.dismiss()
            },
        )
    }
}

@Composable
private fun ReparseAllDialog(
    state: ReparseUiState,
    onReparse: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    val isRunning = state is ReparseUiState.Running

    AlertDialog(
        onDismissRequest = { if (!isRunning) onDismiss() },
        modifier = Modifier.dismissKeyboardOnTapOutside(),
        title = { Text(DataToolsStrings.reparseTitle) },
        text = {
            ReparseDialogContent(
                password = password,
                onPasswordChange = { password = it },
                isRunning = isRunning,
                status = state.toBackupStatus(),
            )
        },
        confirmButton = {
            TextButton(
                enabled = password.isNotBlank() && !isRunning,
                onClick = {
                    onReparse(password)
                    password = "" // used, so no longer kept
                },
            ) {
                Text(DataToolsStrings.reparseButton)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isRunning) {
                Text(AppStrings.btnCancel)
            }
        },
    )
}

@Composable
private fun ReparseDialogContent(
    password: String,
    onPasswordChange: (String) -> Unit,
    isRunning: Boolean,
    status: BackupStatus?,
) {
    var fieldValue by remember(password) {
        mutableStateOf(TextFieldValue(text = password, selection = TextRange(password.length)))
    }
    Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpacingSmall)) {
        Text(DataToolsStrings.reparseBody, style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(
            value = fieldValue,
            onValueChange = {
                fieldValue = it.copy(selection = TextRange(it.text.length))
                onPasswordChange(it.text)
            },
            label = { Text(DataToolsStrings.reparsePasswordLabel) },
            singleLine = true,
            enabled = !isRunning,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth().testTag(ReparsePasswordFieldTestTag),
        )
        if (isRunning) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        status?.let { StatusMessage(status = it) }
    }
}

private fun ReparseUiState.toBackupStatus(): BackupStatus? =
    when (this) {
        ReparseUiState.Idle, ReparseUiState.Running -> null
        ReparseUiState.Failed -> BackupStatus(DataToolsStrings.reparseFailed, isSuccess = false)
        is ReparseUiState.Done -> {
            val base = "${DataToolsStrings.reparseSuccessPrefix}${summary.succeeded}/${summary.total}"
            val failedNote =
                if (summary.failedDates.isEmpty()) "" else " — ${DataToolsStrings.reparseFailedSuffix}${summary.failedDates.joinToString()}"
            BackupStatus(message = base + failedNote, isSuccess = summary.failedDates.isEmpty())
        }
    }
