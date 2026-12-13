package com.payslipmax.pdfparser.guide.domain

import com.payslipmax.pdfparser.guide.model.GuideBasis

/**
 * The warnings a shared card image carries (plan 25, decision P1): every one is drawn on the image and none is ever cut, because a
 * forwarded image has no app around it. Flags and raw dates only; the app words them. [GuideTrust.updated] is left out on purpose: it
 * comes from the change log, which never reaches a share.
 */
data class GuideShareTrust(
    /** The bundle's `rates_as_of` ("YYYY-MM"), set only on a card with the RATES chip. */
    val ratesAsOf: String?,
    val amended: Boolean,
    val unverified: Boolean,
    val noOfficialSource: Boolean,
    /** The day a newer rule took over ("YYYY-MM-DD"), set only on a replaced card. */
    val replacedOn: String?,
    val basis: GuideBasis?,
) {
    companion object {
        fun of(trust: GuideTrust): GuideShareTrust =
            GuideShareTrust(trust.ratesAsOf, trust.amended, trust.unverified, trust.noOfficialSource, trust.replacedUntil, trust.basis)
    }
}

/**
 * What one shared rule card image shows (plan 25). Built only from the card's public text, its cite and [GuideShareTrust]: there is
 * deliberately no field for the details text, a personal figure, a note, a name or a service number, so none can reach an image.
 * [rulesAsOf] is the bundle's `generated` date ("YYYY-MM-DD"), printed so a forward seen months later shows its age.
 */
sealed interface GuideShareImage {
    val facetLabel: String
    val title: String
    val answer: String
    val trust: GuideShareTrust
    val rulesAsOf: String

    /** A free user's image (owner decision D1): the public half only. It has no field that could hold the cite or a section. */
    data class Lite(
        override val facetLabel: String,
        override val title: String,
        override val answer: String,
        override val trust: GuideShareTrust,
        override val rulesAsOf: String,
    ) : GuideShareImage

    /**
     * A Premium image with every section. A tall card is cut by [cut] in the owner's order (D5): Watch out, then Attach, then key
     * points after the third. The cite, the title, the answer and [trust] are outside a cut's reach.
     */
    data class Full(
        override val facetLabel: String,
        override val title: String,
        override val answer: String,
        override val trust: GuideShareTrust,
        override val rulesAsOf: String,
        val cite: String,
        val key: List<String>,
        val attach: List<String>,
        val watch: List<String>,
        val cutLevel: Int = 0,
    ) : GuideShareImage {
        val shownWatch: List<String> get() = if (cutLevel >= CUT_WATCH) emptyList() else watch
        val shownAttach: List<String> get() = if (cutLevel >= CUT_ATTACH) emptyList() else attach
        val shownKey: List<String> get() = if (cutLevel >= CUT_KEY) key.take(KEY_POINTS_KEPT) else key

        /** True only when a cut hid something, so the "full checklist in the app" line never sits on a complete image. */
        val isCut: Boolean get() = shownWatch.size < watch.size || shownAttach.size < attach.size || shownKey.size < key.size

        fun cut(level: Int): Full = copy(cutLevel = level.coerceIn(0, MAX_CUT_LEVEL))

        companion object {
            private const val CUT_WATCH = 1
            private const val CUT_ATTACH = 2
            private const val CUT_KEY = 3
            const val MAX_CUT_LEVEL = CUT_KEY
            const val KEY_POINTS_KEPT = 3
        }
    }
}
