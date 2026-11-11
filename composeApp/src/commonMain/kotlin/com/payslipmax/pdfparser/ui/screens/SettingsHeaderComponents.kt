package com.payslipmax.pdfparser.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.payslipmax.pdfparser.ui.theme.AppDimensions
import com.payslipmax.pdfparser.ui.theme.AppStrings

@Composable
fun OfflineStatusPill(
    modifier: Modifier = Modifier,
) {
    val isDark = androidx.compose.foundation.isSystemInDarkTheme()
    Surface(
        shape = RoundedCornerShape(percent = 50),
        color =
            if (isDark) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
            } else {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
            },
        border = BorderStroke(AppDimensions.BorderThin, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = AppDimensions.SpacingSmall, vertical = AppDimensions.SpacingTiny),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpacingTiny),
        ) {
            Text(AppStrings.checkMark, fontSize = AppDimensions.TextSizeSmall, color = MaterialTheme.colorScheme.primary)
            Text(
                text = AppStrings.settingsOfflineFirst,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
fun SettingsCategoryHeader(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimensions.PaddingMedium)
                .padding(top = AppDimensions.SpacingMedium, bottom = AppDimensions.SpacingTiny),
    )
}

@Composable
fun SettingsCategoryCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppDimensions.CornerRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(AppDimensions.BorderThin, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        content = content,
    )
}

@Composable
fun SettingsRow(
    icon: String,
    title: String,
    subtitle: String? = null,
    badge: String? = null,
    titleColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    onClick: (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val clickableModifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .then(clickableModifier)
                .padding(horizontal = AppDimensions.PaddingMedium, vertical = AppDimensions.SpacingLarge),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f).padding(end = AppDimensions.SpacingSmall),
        ) {
            SettingsRowIcon(icon)
            Column {
                SettingsRowTitleBox(title = title, titleColor = titleColor, badge = badge)
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        SettingsRowTrailingContent(onClick = onClick, trailingContent = trailingContent)
    }
}

/** One fixed-width icon column for every settings row, so titles line up whatever glyph a row uses. */
@Composable
fun SettingsRowIcon(icon: String) {
    Box(
        modifier = Modifier.width(AppDimensions.SettingsIconColumnWidth).padding(end = AppDimensions.SpacingMedium),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(icon, fontSize = AppDimensions.TextSizeExtraLarge)
    }
}

@Composable
private fun SettingsRowTitleBox(
    title: String,
    titleColor: androidx.compose.ui.graphics.Color,
    badge: String?,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpacingSmall),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = titleColor,
        )
        if (badge != null) {
            ProBadgePill(text = badge)
        }
    }
}

@Composable
private fun ProBadgePill(text: String) {
    Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(percent = 50),
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = AppDimensions.SpacingSmall, vertical = AppDimensions.SpacingTiny),
        )
    }
}

@Composable
private fun SettingsRowTrailingContent(
    onClick: (() -> Unit)?,
    trailingContent: @Composable (() -> Unit)?,
) {
    if (trailingContent != null) {
        trailingContent()
    } else if (onClick != null) {
        Text(AppStrings.rowArrow, fontSize = AppDimensions.TextSizeLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
