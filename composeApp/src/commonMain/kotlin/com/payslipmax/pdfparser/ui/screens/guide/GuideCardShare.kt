package com.payslipmax.pdfparser.ui.screens.guide

import com.payslipmax.pdfparser.guide.domain.GuideIndex
import com.payslipmax.pdfparser.guide.domain.GuideShareCaption
import com.payslipmax.pdfparser.guide.domain.GuideShareCaptionLabels
import com.payslipmax.pdfparser.guide.domain.GuideShareImage
import com.payslipmax.pdfparser.guide.domain.GuideShareLabels
import com.payslipmax.pdfparser.guide.domain.GuideShareParts
import com.payslipmax.pdfparser.guide.domain.GuideShareText
import com.payslipmax.pdfparser.guide.domain.GuideShareTrust
import com.payslipmax.pdfparser.ui.theme.GuideMaintenanceStrings
import com.payslipmax.pdfparser.ui.theme.GuideShareImageStrings
import com.payslipmax.pdfparser.ui.theme.GuideStrings

private val ShareLabels =
    GuideShareLabels(
        header = GuideStrings.shareHeader,
        answer = GuideStrings.shareAnswer,
        keyPoints = GuideStrings.shareKeyPoints,
        attach = GuideStrings.shareAttach,
        watchOut = GuideStrings.shareWatchOut,
        authority = GuideStrings.shareAuthority,
        unverified = GuideStrings.shareUnverified,
        replacedOn = GuideMaintenanceStrings.shareReplacedOn,
        replacedApplies = GuideMaintenanceStrings.shareReplacedApplies,
    )

/**
 * The claim note for this card, or null for a locked card (it holds no key points or cite to share). Built from the
 * card's public text and cite only: the personal figure and details are not in [GuideShareParts].
 */
internal fun GuideCardContent.shareNote(): String? =
    full?.let {
        GuideShareText.build(GuideShareParts(title, answer, it.key, it.attach, it.watch, it.cite, trust.unverified, trust.replacedUntil?.let(GuideMaintenanceStrings::day), trust.basis?.let(GuideStrings::shareBasis)), ShareLabels)
    }

/**
 * The image this card shares (plan 25): [GuideShareImage.Full] while the paid half is open, [GuideShareImage.Lite] while it is
 * locked (D1), and null on the TD summary card, which keeps its own share (D4). Read from the public text, the cite and the trust
 * flags only; the details text and the personal figure in [GuideCardFull] are never touched here.
 */
internal fun GuideCardContent.shareImage(): GuideShareImage? {
    if (isTdSummary) return null
    val shareTrust = GuideShareTrust.of(trust)
    val paid = full ?: return GuideShareImage.Lite(facetLabel, title, answer, shareTrust, rulesAsOf)
    return GuideShareImage.Full(facetLabel, title, answer, shareTrust, rulesAsOf, paid.cite, paid.key, paid.attach, paid.watch)
}

private val CaptionLabels =
    GuideShareCaptionLabels(
        authority = GuideStrings.shareAuthority,
        getApp = GuideShareImageStrings.captionGetApp,
        android = GuideShareImageStrings.captionAndroid,
        iphone = GuideShareImageStrings.captionIphone,
    )

/** The text sent beside the image, with the card's warnings in the claim note's own words. */
internal fun GuideShareImage.caption(): String = GuideShareCaption.build(this, trust.captionWarnings(), CaptionLabels)

/** As in the claim note: the replaced line first, then the unverified warning, or else the basis line (never both). */
private fun GuideShareTrust.captionWarnings(): List<String> =
    listOfNotNull(
        replacedOn?.let { "${GuideMaintenanceStrings.shareReplacedOn} ${GuideMaintenanceStrings.day(it)}. ${GuideMaintenanceStrings.shareReplacedApplies}" },
        if (unverified) GuideStrings.shareUnverified else basis?.let(GuideStrings::shareBasis),
    )

/** Guide Home's pinned rows, in the order given; an id the bundle does not hold is skipped. */
internal fun GuideIndex.pinnedRows(cardIds: List<String>): List<GuideFeedRow> =
    cardIds.mapNotNull { id ->
        card(id)?.let { GuideFeedRow(it.id, it.title, it.answer, bundle.facets[it.facet].orEmpty(), alsoHomeTitle = null, trust = trust(it)) }
    }
