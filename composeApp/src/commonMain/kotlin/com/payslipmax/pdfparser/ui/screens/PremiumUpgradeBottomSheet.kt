@file:OptIn(ExperimentalMaterial3Api::class)

package com.payslipmax.pdfparser.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.payslipmax.pdfparser.ui.premium.PurchaseJob
import com.payslipmax.pdfparser.ui.premium.PurchaseUiState
import com.payslipmax.pdfparser.ui.premium.closesAfterMs
import com.payslipmax.pdfparser.ui.premium.purchaseStatus
import com.payslipmax.pdfparser.ui.theme.AppDimensions
import kotlinx.coroutines.delay

@Composable
private fun SheetLifecycleEffects(
    onPresented: () -> Unit,
    closesAfterMs: Long?,
    onDismissRequest: () -> Unit,
) {
    // Re-read the store price as the sheet opens: the startup read can predate StoreKit resolving
    // the storefront, and this sheet is where the quoted price becomes a commitment.
    LaunchedEffect(Unit) { onPresented() }

    LaunchedEffect(closesAfterMs) {
        closesAfterMs?.let { delayMs ->
            delay(delayMs)
            onDismissRequest()
        }
    }
}

/** The upgrade sheet for a purchase or restore that is in [state]. It keeps nothing itself, so it can close and come back at any moment. */
@Composable
fun PremiumUpgradeBottomSheet(
    state: PurchaseUiState,
    onDismissRequest: () -> Unit,
    onUnlockClick: () -> Unit,
    onRestoreClick: () -> Unit = {},
    onTermsClick: (() -> Unit)? = null,
    onPrivacyClick: (() -> Unit)? = null,
    price: String? = null,
    onPresented: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    SheetLifecycleEffects(onPresented, closesAfterMs(state), onDismissRequest)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        UpgradeSheetContent(
            price = price,
            isPurchasing = state == PurchaseUiState.Running(PurchaseJob.BUY),
            isRestoring = state == PurchaseUiState.Running(PurchaseJob.RESTORE),
            status = purchaseStatus(state),
            onUnlockClick = onUnlockClick,
            onRestoreClick = onRestoreClick,
            onCloseClick = onDismissRequest,
            onTermsClick = onTermsClick,
            onPrivacyClick = onPrivacyClick,
        )
    }
}

@Composable
private fun UpgradeSheetContent(
    price: String?,
    isPurchasing: Boolean,
    isRestoring: Boolean,
    status: BackupStatus?,
    onUnlockClick: () -> Unit,
    onRestoreClick: () -> Unit,
    onCloseClick: () -> Unit,
    onTermsClick: (() -> Unit)?,
    onPrivacyClick: (() -> Unit)?,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = AppDimensions.PaddingMedium)
                .padding(bottom = AppDimensions.PaddingLarge),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppDimensions.SpacingLarge),
    ) {
        UpgradeHeaderSection()
        UpgradeBenefitsSection()
        UpgradePricingSection(price = price)
        UpgradeActionsSection(
            isPurchasing = isPurchasing,
            isRestoring = isRestoring,
            canPurchase = price != null,
            onUnlockClick = onUnlockClick,
            onRestoreClick = onRestoreClick,
            onCloseClick = onCloseClick,
        )
        UpgradeLegalFooter(onTermsClick = onTermsClick, onPrivacyClick = onPrivacyClick)
        status?.let { StatusMessage(status = it) }
    }
}
