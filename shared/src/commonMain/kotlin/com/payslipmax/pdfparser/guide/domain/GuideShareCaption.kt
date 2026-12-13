package com.payslipmax.pdfparser.guide.domain

import com.payslipmax.pdfparser.subscription.StoreListing

/** The words around a share caption. They are passed in, so the copy lives only in the app's string files. */
data class GuideShareCaptionLabels(
    val authority: String,
    val getApp: String,
    val android: String,
    val iphone: String,
)

/**
 * The text sent beside a shared card image (plan 25, decision P4): the title, the authority on a [GuideShareImage.Full] only (D1 keeps
 * it Premium), the card's warnings already worded by the app (the caption can be copied without the image, so an unverified authority
 * must not travel bare), then both store links from [StoreListing]. Pure and fixed in layout; an empty block is left out.
 */
object GuideShareCaption {
    fun build(
        image: GuideShareImage,
        warnings: List<String>,
        labels: GuideShareCaptionLabels,
    ): String {
        val cite = (image as? GuideShareImage.Full)?.cite?.takeIf { it.isNotBlank() }
        val links = "${labels.getApp}\n${labels.android} ${StoreListing.PLAY_URL}\n${labels.iphone} ${StoreListing.APP_STORE_URL}"
        val blocks =
            listOfNotNull(
                image.title,
                cite?.let { "${labels.authority} $it" },
                warnings.takeIf { it.isNotEmpty() }?.joinToString("\n"),
                links,
            )
        return blocks.joinToString("\n\n")
    }
}
