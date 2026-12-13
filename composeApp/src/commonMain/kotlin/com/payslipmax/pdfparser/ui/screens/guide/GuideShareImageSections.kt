package com.payslipmax.pdfparser.ui.screens.guide

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import com.payslipmax.pdfparser.guide.domain.GuideShareImage
import com.payslipmax.pdfparser.ui.theme.GuideShareImageStrings
import com.payslipmax.pdfparser.ui.theme.GuideStrings
import com.payslipmax.pdfparser.ui.theme.ShareCardColors
import com.payslipmax.pdfparser.ui.theme.ShareCardDimensions
import com.payslipmax.pdfparser.ui.theme.ShareCardText

private val AuthorityShape = RoundedCornerShape(ShareCardDimensions.BoxRadius)

/**
 * The Premium half of the image (D1, D5): the authority, the key points, then Attach and Watch out side by side, each only as far as
 * [GuideShareImage.Full]'s cut level shows it, and the "full checklist" line only when something was cut. Headings reuse the card
 * screen's section names, so a section is called the same in the app and on a forward.
 */
@Composable
internal fun ShareFullSections(image: GuideShareImage.Full) {
    if (image.cite.isNotBlank()) ShareAuthorityBox(image.cite)
    ShareList(GuideStrings.sectionKeyPoints, image.shownKey, ShareCardText.KeyPoint)
    val sides =
        listOf(
            Triple(GuideStrings.sectionAttach, image.shownAttach, ShareCardColors.Muted),
            Triple(GuideStrings.sectionWatchOut, image.shownWatch, ShareCardColors.WatchOut),
        ).filter { it.second.isNotEmpty() }
    if (sides.isNotEmpty()) {
        Row(horizontalArrangement = Arrangement.spacedBy(ShareCardDimensions.ColumnGap)) {
            sides.forEach { (label, items, color) ->
                Column(Modifier.weight(1f)) { ShareList(label, items, ShareCardText.SidePoint, color) }
            }
        }
    }
    if (image.isCut) BasicText(GuideShareImageStrings.fullChecklist, style = ShareCardText.CutNote)
}

@Composable
private fun ShareAuthorityBox(cite: String) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(ShareCardColors.AuthorityFill, AuthorityShape)
                .border(BorderStroke(ShareCardDimensions.BoxBorder, ShareCardColors.AuthorityBorder), AuthorityShape)
                .padding(horizontal = ShareCardDimensions.BoxPadH, vertical = ShareCardDimensions.BoxPadV),
        verticalArrangement = Arrangement.spacedBy(ShareCardDimensions.BoxGap),
    ) {
        BasicText(GuideStrings.sectionAuthority.uppercase(), style = ShareCardText.Label.copy(color = ShareCardColors.AuthorityLabel))
        BasicText(cite, style = ShareCardText.Authority)
    }
}

/** A labelled bullet list; nothing is drawn for an empty one, so a card without (or cut to without) a section has no bare heading. */
@Composable
private fun ShareList(
    label: String,
    items: List<String>,
    style: TextStyle,
    labelColor: Color = ShareCardColors.Muted,
) {
    if (items.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(ShareCardDimensions.LabelGap)) {
        BasicText(label.uppercase(), style = ShareCardText.Label.copy(color = labelColor))
        Column(verticalArrangement = Arrangement.spacedBy(ShareCardDimensions.ListGap)) {
            items.forEach { item ->
                Row(horizontalArrangement = Arrangement.spacedBy(ShareCardDimensions.BulletGap)) {
                    BasicText(GuideStrings.bullet, style = style)
                    BasicText(item, style = style)
                }
            }
        }
    }
}
