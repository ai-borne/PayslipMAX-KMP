package com.payslipmax.pdfparser.ui.screens.guide

import com.payslipmax.pdfparser.guide.domain.GuideIndex
import com.payslipmax.pdfparser.guide.domain.GuideShareCaption
import com.payslipmax.pdfparser.guide.domain.GuideShareCaptionLabels
import com.payslipmax.pdfparser.guide.domain.GuideShareImage
import com.payslipmax.pdfparser.guide.domain.GuideShareLabels
import com.payslipmax.pdfparser.guide.domain.GuideShareParts
import com.payslipmax.pdfparser.guide.domain.GuideShareText
import com.payslipmax.pdfparser.guide.domain.GuideShareTrust
import com.payslipmax.pdfparser.guide.model.GuideBasis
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

/** The caption's warnings, in the claim note's words (they travel without a chip to name them). */
private fun GuideShareTrust.captionWarnings(): List<String> = warnings(GuideStrings.shareUnverified, GuideStrings::shareBasis)

/** The lines in the image's "check before you rely on it" box: the card screen's own notices, as the chips beside them name the kind. */
internal fun GuideShareTrust.imageWarnings(): List<String> = warnings(GuideStrings.unverifiedWarning, GuideStrings::basisWarning)

/** One rule for every share (P1): the replaced line first, then the unverified warning, or else the basis line (never both). */
private fun GuideShareTrust.warnings(
    unverifiedLine: String,
    basisLine: (GuideBasis) -> String,
): List<String> =
    listOfNotNull(
        replacedOn?.let { "${GuideMaintenanceStrings.shareReplacedOn} ${GuideMaintenanceStrings.day(it)}. ${GuideMaintenanceStrings.shareReplacedApplies}" },
        if (unverified) unverifiedLine else basis?.let(basisLine),
    )

/** How a chip on the image is coloured: a warning, a change to the rule, or plain information. */
internal enum class ShareChipTone { WARNING, CHANGE, INFO }

internal data class ShareChip(val text: String, val tone: ShareChipTone)

/**
 * The image's chips, with the card screen's labels and in its order (the change-log "Updated" chip excepted, see [GuideShareTrust]).
 * Every one is a P1 trust mark: the image draws them on the full and the lite card alike, and no cut level reaches them.
 */
internal fun GuideShareTrust.imageChips(): List<ShareChip> =
    listOfNotNull(
        replacedOn?.let { ShareChip(GuideMaintenanceStrings.chipReplacedOn(it), ShareChipTone.WARNING) },
        ratesAsOf?.let { ShareChip(GuideStrings.chipRatesAsOf(it), ShareChipTone.INFO) },
        ShareChip(GuideStrings.chipAmended, ShareChipTone.CHANGE).takeIf { amended },
        ShareChip(GuideStrings.chipUnverified, ShareChipTone.WARNING).takeIf { unverified },
        basis?.let { ShareChip(GuideStrings.basisChip(it), ShareChipTone.WARNING) },
        ShareChip(GuideStrings.chipNoOfficialSource, ShareChipTone.INFO).takeIf { noOfficialSource },
    )

/** Guide Home's pinned rows, in the order given; an id the bundle does not hold is skipped. */
internal fun GuideIndex.pinnedRows(cardIds: List<String>): List<GuideFeedRow> =
    cardIds.mapNotNull { id ->
        card(id)?.let { GuideFeedRow(it.id, it.title, it.answer, bundle.facets[it.facet].orEmpty(), alsoHomeTitle = null, trust = trust(it)) }
    }
