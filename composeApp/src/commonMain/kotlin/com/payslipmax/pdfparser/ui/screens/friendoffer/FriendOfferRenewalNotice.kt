package com.payslipmax.pdfparser.ui.screens.friendoffer

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.payslipmax.pdfparser.billing.BillingManager
import com.payslipmax.pdfparser.billing.SubscriptionState
import com.payslipmax.pdfparser.rating.currentTimeMillis
import com.payslipmax.pdfparser.ui.platform.FriendOfferStore
import com.payslipmax.pdfparser.ui.platform.friendOfferStore
import com.payslipmax.pdfparser.ui.screens.backupDateText
import com.payslipmax.pdfparser.ui.theme.AppDimensions
import com.payslipmax.pdfparser.ui.theme.AppStringsFriendOffer
import kotlinx.coroutines.flow.StateFlow
import org.koin.compose.koinInject

/**
 * Read-only rule for the renewal heads-up. Pure: state, store, config and the clock in, text or null out. It never changes
 * access; `hasAccess()` does not read it. Shown only where the offer renews (Play), for a free period ending within a week.
 */
object FriendOfferRenewalNotice {
    private const val WINDOW_MS = 7L * 24 * 60 * 60 * 1000

    fun forState(
        state: SubscriptionState,
        store: FriendOfferStore,
        config: FriendOfferConfig,
        nowMs: Long,
    ): String? {
        if (!config.renews(store) || state !is SubscriptionState.Active) return null
        val expiry = state.expirationTimestampMs
        val remaining = expiry - nowMs
        val due = state.inFreeOfferPeriod && state.autoRenewing && expiry > 0L && remaining > 0L && remaining <= WINDOW_MS
        return if (due) AppStringsFriendOffer.renewalNotice(backupDateText(expiry), store) else null
    }
}

/** Shows the notice above a card on Settings and the Premium screen; emits nothing unless the Friend Offer is enabled and the rule fires. */
@Composable
fun FriendOfferRenewalNotice(
    billingState: StateFlow<SubscriptionState> = koinInject<BillingManager>().subscriptionState,
    enabled: Boolean = isFriendOfferEnabled(),
    store: FriendOfferStore = friendOfferStore(),
    config: FriendOfferConfig = FriendOfferConfig.DEFAULT,
    nowMs: () -> Long = ::currentTimeMillis,
    modifier: Modifier = Modifier,
) {
    if (!enabled) return
    val state by billingState.collectAsState()
    val text = FriendOfferRenewalNotice.forState(state, store, config, nowMs()) ?: return
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppDimensions.CornerRadiusMedium),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(AppDimensions.PaddingMedium),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}
