package com.payslipmax.pdfparser.ui.screens.guide.part2

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.payslipmax.pdfparser.ui.screens.CardTint
import com.payslipmax.pdfparser.ui.screens.FlatBorderedCard
import com.payslipmax.pdfparser.ui.theme.AppDimensions

private const val BANNER_ALPHA = 0.12f
private val PillShape = RoundedCornerShape(percent = 50)
private val BannerShape = RoundedCornerShape(AppDimensions.CornerRadiusMedium)

/** One panel of a Part II screen: the app's flat bordered card with the screen's usual spacing, so a screen reads as a few grouped blocks. */
@Composable
internal fun Part2Panel(
    modifier: Modifier = Modifier,
    tint: CardTint = CardTint.Neutral,
    content: @Composable ColumnScope.() -> Unit,
) = FlatBorderedCard(modifier = modifier, tint = tint, content = content)

/**
 * A section heading in the Part II screens: the title in [tint] with a count pill, so a long list reads as groups rather than one flat run.
 * The count is a number the screen already shows elsewhere; no order number, code or date goes through here.
 */
@Composable
internal fun Part2SectionHeader(
    title: String,
    count: Int,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpacingSmall)) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = tint)
        Text(
            count.toString(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = tint,
            modifier = Modifier.background(tint.copy(alpha = BANNER_ALPHA), PillShape).padding(horizontal = AppDimensions.SpacingSmall, vertical = AppDimensions.SpacingTwo),
        )
    }
}

/** A tinted note box (the chain warning, a size warning): the message in [tint] on a faint wash of the same colour. */
@Composable
internal fun Part2Banner(
    text: String,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = tint,
        modifier = modifier.background(tint.copy(alpha = BANNER_ALPHA), BannerShape).padding(AppDimensions.SpacingMedium),
    )
}
