package com.payslipmax.pdfparser.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.payslipmax.pdfparser.ui.premium.PremiumPriceViewModel
import com.payslipmax.pdfparser.ui.premium.PurchaseViewModel
import org.koin.compose.koinInject

/**
 * The premium upgrade sheet wired to the app's one purchase and its price. A screen that keeps the privacy policy in-app passes
 * [onPrivacyClick]; otherwise the sheet opens the web page. Closing it puts a result away, while a purchase that still runs goes on, and its
 * result waits for the next time a sheet opens.
 *
 * A screen keeps "the sheet is open" with `rememberSaveable`, so that a dark-mode switch, which builds the Android screens anew, brings it back.
 */
@Composable
internal fun PayslipUpgradeSheet(
    onDismiss: () -> Unit,
    onPrivacyClick: (() -> Unit)? = null,
    purchases: PurchaseViewModel = koinInject(),
    prices: PremiumPriceViewModel = koinInject(),
) {
    val price by prices.price.collectAsState()
    val state by purchases.state.collectAsState()
    PremiumUpgradeBottomSheet(
        state = state,
        onDismissRequest = {
            purchases.dismiss()
            onDismiss()
        },
        onUnlockClick = purchases::buy,
        onRestoreClick = purchases::restore,
        onPrivacyClick = onPrivacyClick,
        price = price,
        onPresented = prices::refresh,
    )
}
