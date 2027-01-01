package com.payslipmax.pdfparser.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.payslipmax.pdfparser.Screen
import com.payslipmax.pdfparser.subscription.isFreeLaunchModePlatform
import com.payslipmax.pdfparser.telemetry.InstallationIdManager
import com.payslipmax.pdfparser.ui.*
import com.payslipmax.pdfparser.ui.backup.BackupRestoreViewModel
import com.payslipmax.pdfparser.ui.screens.friendoffer.FriendOfferRenewalNotice
import com.payslipmax.pdfparser.ui.screens.friendoffer.FriendOfferSettingsEntry
import com.payslipmax.pdfparser.ui.screens.guide.part2.orders.VaultSizeSettings
import com.payslipmax.pdfparser.ui.settings.PreferencesViewModel
import com.payslipmax.pdfparser.ui.support.IssueReporter
import com.payslipmax.pdfparser.ui.theme.AppDimensions
import com.payslipmax.pdfparser.ui.theme.AppStrings
import com.payslipmax.pdfparser.ui.theme.AppStringsPremium
import kotlinx.coroutines.flow.first
import org.koin.compose.koinInject

@Composable
fun AccountSubscriptionSection(
    viewModel: PayslipViewModel,
    uiState: PayslipUiState,
    onUpgradePrompt: () -> Unit,
    onNavigateTo: (Screen) -> Unit,
    friendOfferEntry: @Composable () -> Unit = { FriendOfferSettingsEntry() },
    preferences: PreferencesViewModel = koinInject(),
) {
    val premiumPrice by viewModel.premiumPriceState.collectAsState()

    FriendOfferRenewalNotice(viewModel.billingManager.subscriptionState)
    SettingsCategoryCard {
        ProfileOverridesCard(preferences = preferences)
        if (!isFreeLaunchModePlatform()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            PremiumSettingsCardContentRow(
                isPremiumEnabled = uiState.isPremiumEnabled,
                onUpgradePrompt = onUpgradePrompt,
                price = premiumPrice,
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        SettingsRow(
            icon = "✨",
            title = AppStringsPremium.premiumCatalogTitleDisplay,
            subtitle = AppStringsPremium.premiumCatalogSettingsEntrySubtitleDisplay,
            onClick = { onNavigateTo(Screen.PremiumFeatures) },
        )
        friendOfferEntry()
    }
}

@Composable
fun SecuritySection(
    viewModel: PayslipViewModel,
    uiState: PayslipUiState,
    preferences: PreferencesViewModel = koinInject(),
) {
    val choices by preferences.uiState.collectAsState()
    SettingsCategoryHeader(title = AppStrings.settingsSecurityPrivacyHeader)
    SettingsCategoryCard {
        PasscodeSettingsCard(
            isLockEnabled = uiState.isLockEnabled,
            onLockToggle = { enabled, pin -> viewModel.setLockEnabled(enabled, pin) },
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        SettingsRow(
            icon = "🛡️",
            title = AppStrings.settingsSecurityEncryptionStatusLabel,
            subtitle = AppStrings.settingsSecurityEncryptionStatusSubtitle,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        SettingsRow(
            icon = "📊",
            title = AppStrings.settingsTelemetryLabel,
            subtitle = AppStrings.settingsTelemetryDesc,
            trailingContent = {
                Switch(
                    checked = choices.isTelemetryEnabled,
                    onCheckedChange = { preferences.setTelemetryEnabled(it) },
                )
            },
        )
    }
}

@Composable
fun PreferencesSection(preferences: PreferencesViewModel = koinInject()) {
    val choices by preferences.uiState.collectAsState()
    SettingsCategoryHeader(title = AppStrings.settingsThemeLabel)
    SettingsCategoryCard {
        ThemeSelectionCard(
            currentTheme = choices.appTheme,
            onThemeSelect = { preferences.setAppTheme(it) },
        )
    }
}

@Composable
fun DataManagementSection(
    viewModel: PayslipViewModel,
    onUpgradePrompt: () -> Unit,
    onPickBackup: (onResult: (String) -> Unit) -> Unit,
    // One per process (docs/Plan/14a P7), so a backup or restore outlives this screen and the app lock.
    backup: BackupRestoreViewModel = koinInject(),
) {
    SettingsCategoryHeader(title = AppStrings.settingsDataManagementHeader)
    SettingsCategoryCard {
        BackupRestoreSettingsCard(
            backup = backup,
            // Waits for the list: counted before it is read, a full phone would look empty and Restore would replace it without asking.
            contents = { BackupContents(viewModel.storedPayslips.first { it.isLoaded }.payslips.size, backup.part2ItemCount()) },
            onPickBackup = onPickBackup,
            canBackup = viewModel.rememberHasAccess(com.payslipmax.pdfparser.subscription.FeatureGate.BACKUP_RESTORE),
            onUpgradePrompt = onUpgradePrompt,
        )
        VaultSizeSettings()
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        ReparseAllCard(
            onReparseClick = { pw, onComplete -> viewModel.reparseAllPayslips(pw, onComplete) },
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        DangerZoneCard(
            onDeleteAllClick = { viewModel.clearAllData() },
        )
    }
}

@Composable
fun HelpSupportSection(
    onNavigateTo: (Screen) -> Unit,
    issueReporter: IssueReporter = koinInject(),
) {
    var showReportIssueDialog by remember { mutableStateOf(false) }
    if (showReportIssueDialog) {
        ReportIssueDialog(
            onDismiss = { showReportIssueDialog = false },
            onSend = { issueReporter.submitIssueReport(it) },
        )
    }
    SettingsCategoryHeader(title = AppStrings.settingsHelpDocsHeader)
    SettingsCategoryCard {
        SettingsRow(
            icon = "❓",
            title = AppStrings.settingsHelpFaqTitle,
            onClick = { onNavigateTo(Screen.FAQ) },
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        SettingsRow(
            icon = "📜",
            title = AppStrings.settingsHelpPrivacyTitle,
            onClick = { onNavigateTo(Screen.PrivacyPolicy) },
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        SettingsRow(
            icon = "🛠️",
            title = com.payslipmax.pdfparser.ui.theme.AppStringsSupport.settingsReportIssueTitle,
            subtitle = com.payslipmax.pdfparser.ui.theme.AppStringsSupport.settingsReportIssueSubtitle,
            onClick = { showReportIssueDialog = true },
        )
    }
}

@Composable
fun SettingsHeader(
    onTitleClick: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.Start,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = AppStrings.navigationSettings,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier =
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onTitleClick,
                    ),
            )
            OfflineStatusPill()
        }
        Spacer(modifier = Modifier.height(AppDimensions.SpacingTiny))
        Text(
            text = AppStrings.settingsSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun VersionFooter(
    modifier: Modifier = Modifier,
    // The same manager the support report uses, so the ID shown here is the one in the email.
    installationIds: InstallationIdManager = koinInject(),
) {
    val anonId = remember { installationIds.getOrCreateInstallationId() }
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(vertical = AppDimensions.PaddingMedium),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppDimensions.SpacingTiny),
    ) {
        Text(
            text = AppStrings.appVersion,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        )
        Text(
            text = "${com.payslipmax.pdfparser.ui.theme.AppStringsSupport.installationIdPrefix}$anonId",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
        )
    }
}
