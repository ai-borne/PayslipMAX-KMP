package com.payslipmax.pdfparser.ui.screens.guide

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.payslipmax.pdfparser.guide.domain.GuideShareImage
import com.payslipmax.pdfparser.guide.domain.GuideShareTrust
import com.payslipmax.pdfparser.ui.theme.GuideShareImageStrings
import com.payslipmax.pdfparser.ui.theme.ShareCardColors
import com.payslipmax.pdfparser.ui.theme.ShareCardDimensions
import com.payslipmax.pdfparser.ui.theme.ShareCardText
import org.jetbrains.compose.resources.painterResource
import pdfparser.composeapp.generated.resources.Res
import pdfparser.composeapp.generated.resources.share_logo

private val ChipShape = RoundedCornerShape(percent = 50)
private val WarningShape = RoundedCornerShape(ShareCardDimensions.WarningRadius)
private val LogoShape = RoundedCornerShape(ShareCardDimensions.LogoRadius)

/**
 * The shared rule card image (plan 25, approved mock): always 1080 px wide, its height following the content. It provides density 1 and
 * font scale 1 itself (P2), so 1 dp is one pixel whatever the phone's settings, and it reads no Material theme value: every colour and
 * style is a [ShareCardColors] / [ShareCardText] token, so a dark-theme phone still gives the light image. The warnings and chips are
 * drawn for every kind of image and never cut (P1); the sections the cut level hides (D5) are dropped by [GuideShareImage.Full].
 */
@Composable
internal fun GuideShareImageCard(
    image: GuideShareImage,
    modifier: Modifier = Modifier,
) {
    CompositionLocalProvider(LocalDensity provides Density(1f, 1f)) {
        Column(modifier.requiredWidth(ShareCardDimensions.Width).background(ShareCardColors.Page)) {
            Column(
                Modifier.fillMaxWidth().padding(
                    start = ShareCardDimensions.PadSide,
                    top = ShareCardDimensions.PadTop,
                    end = ShareCardDimensions.PadSide,
                    bottom = ShareCardDimensions.PadBottom,
                ),
                verticalArrangement = Arrangement.spacedBy(ShareCardDimensions.SectionGap),
            ) {
                ShareHeader(image.facetLabel, image.trust)
                Column(verticalArrangement = Arrangement.spacedBy(ShareCardDimensions.TitleGap)) {
                    BasicText(image.title, style = ShareCardText.Title)
                    BasicText(image.answer, style = ShareCardText.Answer)
                }
                ShareWarningBox(image.trust.imageWarnings())
                if (image is GuideShareImage.Full) ShareFullSections(image)
                ShareFooterLine(GuideShareImageStrings.footer(image.rulesAsOf))
            }
            ShareBrandBand()
        }
    }
}

/**
 * The facet label on the left and the trust chips on the right edge; the chips wrap within their half rather than squeeze the label,
 * and the label sits level with the first row of chips.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShareHeader(
    facetLabel: String,
    trust: GuideShareTrust,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(ShareCardDimensions.HeaderGap)) {
        BasicText(facetLabel.uppercase(), style = ShareCardText.Facet, modifier = Modifier.weight(1f).padding(top = ShareCardDimensions.ChipPadV))
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(ShareCardDimensions.ChipGap, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(ShareCardDimensions.ChipGap),
        ) {
            trust.imageChips().forEach { ShareChipView(it) }
        }
    }
}

@Composable
private fun ShareChipView(chip: ShareChip) {
    val (fill, text) =
        when (chip.tone) {
            ShareChipTone.WARNING -> ShareCardColors.ChipWarningFill to ShareCardColors.ChipWarningText
            ShareChipTone.CHANGE -> ShareCardColors.ChipChangeFill to ShareCardColors.ChipChangeText
            ShareChipTone.INFO -> ShareCardColors.ChipInfoFill to ShareCardColors.ChipInfoText
        }
    BasicText(
        chip.text,
        style = ShareCardText.Chip.copy(color = text),
        modifier = Modifier.background(fill, ChipShape).padding(horizontal = ShareCardDimensions.ChipPadH, vertical = ShareCardDimensions.ChipPadV),
    )
}

/** "Check before you rely on it" with the card's warning lines; nothing is drawn for a card with none. */
@Composable
private fun ShareWarningBox(lines: List<String>) {
    if (lines.isEmpty()) return
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(ShareCardColors.WarningFill, WarningShape)
                .border(BorderStroke(ShareCardDimensions.BoxBorder, ShareCardColors.WarningBorder), WarningShape)
                .padding(horizontal = ShareCardDimensions.WarningPadH, vertical = ShareCardDimensions.WarningPadV),
        horizontalArrangement = Arrangement.spacedBy(ShareCardDimensions.WarningIconGap),
    ) {
        Image(
            Icons.Filled.Warning,
            contentDescription = null,
            colorFilter = ColorFilter.tint(ShareCardColors.WarningIcon),
            modifier = Modifier.size(ShareCardDimensions.WarningIcon),
        )
        Column(verticalArrangement = Arrangement.spacedBy(ShareCardDimensions.ListGap)) {
            BasicText(GuideShareImageStrings.checkBeforeYouRely.uppercase(), style = ShareCardText.Label.copy(color = ShareCardColors.WarningLabel))
            lines.forEach { BasicText(it, style = ShareCardText.Warning) }
        }
    }
}

/** The disclaimer under a hairline (D9). */
@Composable
private fun ShareFooterLine(text: String) {
    Column(verticalArrangement = Arrangement.spacedBy(ShareCardDimensions.FooterPadTop)) {
        Box(Modifier.fillMaxWidth().height(ShareCardDimensions.BoxBorder).background(ShareCardColors.Divider))
        BasicText(text, style = ShareCardText.Footer)
    }
}

/** The brand band (D8, D9): the accent stripe, then the logo, the name and the tagline on the dark band. Nothing link-like (D7). */
@Composable
private fun ShareBrandBand() {
    Box(Modifier.fillMaxWidth().height(ShareCardDimensions.Stripe).background(ShareCardColors.BrandStripe))
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(ShareCardColors.BrandBand)
                .padding(horizontal = ShareCardDimensions.BandPadH, vertical = ShareCardDimensions.BandPadV),
        horizontalArrangement = Arrangement.spacedBy(ShareCardDimensions.BandGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(Res.drawable.share_logo), contentDescription = null, modifier = Modifier.size(ShareCardDimensions.Logo).clip(LogoShape))
        Column(verticalArrangement = Arrangement.spacedBy(ShareCardDimensions.NameGap)) {
            BasicText(GuideShareImageStrings.brandName, style = ShareCardText.BrandName)
            BasicText(GuideShareImageStrings.brandTagline, style = ShareCardText.Tagline)
        }
    }
}
