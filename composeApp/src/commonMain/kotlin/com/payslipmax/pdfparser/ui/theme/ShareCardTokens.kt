package com.payslipmax.pdfparser.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Sizes on the shared rule card image (plan 25), from the approved mock. The card is drawn at density 1 and font scale 1 (decision P2),
 * so 1 dp and 1 sp are each one pixel of the 1080 px wide PNG (D6). The colours are [ShareCardColors].
 */
object ShareCardDimensions {
    val Width = 1080.dp

    /** The tallest image the fit loop aims for: 9:16 at [Width] (D6). */
    val MaxHeight = 1920.dp
    val PadTop = 72.dp
    val PadSide = 80.dp
    val PadBottom = 48.dp
    val SectionGap = 36.dp
    val HeaderGap = 24.dp
    val TitleGap = 20.dp
    val ChipGap = 12.dp
    val ChipPadH = 20.dp
    val ChipPadV = 8.dp
    val BoxBorder = 2.dp
    val BoxRadius = 28.dp
    val BoxPadH = 40.dp
    val BoxPadV = 36.dp
    val BoxGap = 14.dp
    val WarningRadius = 24.dp
    val WarningPadH = 32.dp
    val WarningPadV = 28.dp
    val WarningIcon = 36.dp
    val WarningIconGap = 20.dp
    val ListGap = 10.dp
    val LabelGap = 16.dp
    val BulletGap = 16.dp
    val ColumnGap = 40.dp
    val FooterPadTop = 28.dp
    val Stripe = 6.dp
    val BandPadH = 80.dp
    val BandPadV = 40.dp
    val BandGap = 28.dp
    val Logo = 96.dp
    val LogoRadius = 22.dp
    val NameGap = 4.dp
}

/** Text on the shared card image: the platform system font (decision P3, no font files shipped), in the fixed light palette. */
object ShareCardText {
    private val base = TextStyle(fontFamily = FontFamily.Default)
    val Facet = base.copy(color = ShareCardColors.Facet, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.12.em)
    val Chip = base.copy(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)
    val Title = base.copy(color = ShareCardColors.Title, fontSize = 60.sp, lineHeight = 67.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.01).em)
    val Answer = base.copy(color = ShareCardColors.Answer, fontSize = 34.sp, lineHeight = 48.sp)
    val Label = base.copy(color = ShareCardColors.Muted, fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.14.em)
    val Authority = base.copy(color = ShareCardColors.AuthorityText, fontSize = 34.sp, lineHeight = 47.sp, fontWeight = FontWeight.SemiBold)
    val KeyPoint = base.copy(color = ShareCardColors.ListText, fontSize = 30.sp, lineHeight = 42.sp)
    val SidePoint = base.copy(color = ShareCardColors.ListText, fontSize = 26.sp, lineHeight = 36.sp)
    val Warning = base.copy(color = ShareCardColors.WarningText, fontSize = 27.sp, lineHeight = 38.sp)
    val CutNote = base.copy(color = ShareCardColors.Muted, fontSize = 26.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold)
    val Footer = base.copy(color = ShareCardColors.Muted, fontSize = 23.sp, lineHeight = 33.sp)
    val BrandName = base.copy(color = ShareCardColors.BrandName, fontSize = 46.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.01).em)
    val Tagline = base.copy(color = ShareCardColors.BrandTagline, fontSize = 28.sp, fontWeight = FontWeight.Medium)
}
