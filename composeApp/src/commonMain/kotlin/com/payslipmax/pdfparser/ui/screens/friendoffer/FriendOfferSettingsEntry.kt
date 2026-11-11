package com.payslipmax.pdfparser.ui.screens.friendoffer

import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.payslipmax.pdfparser.ui.platform.FriendOfferStore
import com.payslipmax.pdfparser.ui.platform.friendOfferStore
import com.payslipmax.pdfparser.ui.platform.rememberClipboardCopier
import com.payslipmax.pdfparser.ui.screens.SettingsRow
import com.payslipmax.pdfparser.ui.theme.AppStringsFriendOffer
import com.payslipmax.pdfparser.utils.shareText

/**
 * The Account & Subscription row that opens [FriendOfferSheet]; emits nothing unless [enabled] (the dark-launch flag AND a valid config)
 * and a message can be built. The sheet's open state is local, so nothing survives process death or a tab re-tap by design.
 * [onShare] and [onCopy] default to the platform share sheet and clipboard; tests replace them.
 */
@Composable
fun FriendOfferSettingsEntry(
    enabled: Boolean = isFriendOfferEnabled(),
    store: FriendOfferStore = friendOfferStore(),
    config: FriendOfferConfig = FriendOfferConfig.DEFAULT,
    onShare: (String) -> Unit = { shareText(it, AppStringsFriendOffer.shareChooserTitle) },
    onCopy: (String) -> Unit = rememberClipboardCopier(),
) {
    if (!enabled) return
    val message = FriendOfferMessage.forStore(store, config) ?: return
    var showSheet by remember { mutableStateOf(false) }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    SettingsRow(
        icon = AppStringsFriendOffer.rowIcon,
        title = AppStringsFriendOffer.rowTitle,
        subtitle = AppStringsFriendOffer.rowSubtitle(config.months),
        onClick = { showSheet = true },
    )
    if (showSheet) {
        FriendOfferSheet(
            message = message,
            renewalLine = AppStringsFriendOffer.renewalLine(store, config),
            onShare = onShare,
            onCopy = onCopy,
            onDismiss = { showSheet = false },
        )
    }
}
