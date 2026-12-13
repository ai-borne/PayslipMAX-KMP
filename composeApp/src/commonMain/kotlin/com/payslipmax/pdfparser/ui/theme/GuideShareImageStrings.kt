package com.payslipmax.pdfparser.ui.theme

/**
 * Copy for the shared rule card image and its caption (plan 25). The authority label, the section headings, the chips and every warning
 * reuse the card screen's and the claim note's words in [GuideStrings] and [GuideMaintenanceStrings], so each has one wording wherever
 * it appears. The brand line is fixed copy (decision P5: an app summary, never letter-like).
 */
object GuideShareImageStrings {
    const val brandName = "PayslipMax"
    const val brandTagline = "Payslip & Part II Manager"
    const val captionGetApp = "Get $brandName, $brandTagline:"
    const val captionAndroid = "Android:"
    const val captionIphone = "iPhone:"

    /** The heading of the warning box; the lines in it are the card screen's own notices. */
    const val checkBeforeYouRely = "Check before you rely on it"

    /** Shown only when a tall card dropped a section to fit (D5). */
    const val fullChecklist = "Full checklist in $brandName"

    const val disclaimer = "App summary, not an official document. Verify with the order cited before you claim."

    /** The preview sheet (D2): the image as it will be sent, Share image first, the Premium claim note below it. */
    const val sheetTitle = "Share this card"
    const val shareImage = "Share image"
    const val shareAsText = "Share as text"
    const val previewDescription = "Preview of the image that will be shared"
    const val shareFailed = "The image could not be shared. Try again, or share as text."

    /**
     * iOS asks this once, the first time the officer taps Save Image in the share sheet (Info.plist `NSPhotoLibraryAddUsageDescription`,
     * add-only; without it iOS closes the app on that tap). `OrdersBankCameraUsageTest` keeps the plist equal to this copy.
     */
    const val photosAddUsageDescription = "PayslipMax saves an image to Photos only when you choose Save Image in the share sheet."

    /** The footer line (D9): the bundle's date, so a forward seen months later shows its age; the disclaimer alone if there is none. */
    fun footer(rulesAsOf: String): String = if (rulesAsOf.isBlank()) disclaimer else "Rules as of ${GuideMaintenanceStrings.day(rulesAsOf)} · $disclaimer"
}
