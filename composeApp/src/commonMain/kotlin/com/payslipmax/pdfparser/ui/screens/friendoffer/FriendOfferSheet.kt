package com.payslipmax.pdfparser.ui.screens.friendoffer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.payslipmax.pdfparser.ui.theme.AppDimensions
import com.payslipmax.pdfparser.ui.theme.AppStringsFriendOffer

@Composable
private fun styledMessage(message: String): AnnotatedString {
    val link = SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline)
    val preview = FriendOfferLinks.previewText(message)
    return buildAnnotatedString {
        append(preview)
        FriendOfferLinks.urlRanges(preview).forEach { addStyle(link, it.first, it.last + 1) }
    }
}

/**
 * Stateless apart from the "Copied" confirmation. Previews exactly the [message] that [onShare] and [onCopy] receive, then the
 * privacy line and the store's [renewalLine]. [onDismiss] is also the system back action, via the bottom sheet's own handling.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FriendOfferSheet(
    message: String,
    renewalLine: String,
    onShare: (String) -> Unit,
    onCopy: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var copied by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.navigationBarsPadding().padding(AppDimensions.PaddingMedium).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(AppDimensions.SpacingSmall),
        ) {
            Text(AppStringsFriendOffer.sheetTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(styledMessage(message), style = MaterialTheme.typography.bodyMedium)
            // Play's message already ends with the renewal line; repeat it only when the message does not carry it (App Store).
            if (!message.contains(renewalLine)) {
                Text(renewalLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(AppStringsFriendOffer.privacyLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpacingSmall), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = { onShare(message) }, modifier = Modifier.weight(1f)) { Text(AppStringsFriendOffer.shareLabel) }
                OutlinedButton(
                    onClick = {
                        onCopy(message)
                        copied = true
                    },
                    modifier = Modifier.weight(1f),
                ) { Text(if (copied) AppStringsFriendOffer.copiedLabel else AppStringsFriendOffer.copyLabel) }
            }
        }
    }
}
