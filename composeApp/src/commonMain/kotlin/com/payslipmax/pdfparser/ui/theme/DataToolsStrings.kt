package com.payslipmax.pdfparser.ui.theme

/** Copy of the two maintenance jobs in Settings: re-parsing every payslip, and deleting the payslip data (docs/Plan/17 P10). */
object DataToolsStrings {
    const val reparseRow = "Re-parse All Payslips"
    const val reparseSubtitle = "Fix payslips parsed before an app update"
    const val reparseTitle = "Re-parse All Payslips"
    const val reparseBody = "Re-runs every saved payslip through the current parser and replaces its stored result. Your saved corrections are kept. Enter your payslip PDF password to continue."
    const val reparsePasswordLabel = "Payslip PDF Password"
    const val reparseButton = "Re-parse All"
    const val reparseSuccessPrefix = "Re-parsed "
    const val reparseFailedSuffix = "Could not re-parse: "
    const val reparseFailed = "The re-parse could not finish. No payslip was lost. Please try again."

    const val wipeRow = "Reset App & Clear Data"
    const val wipeSubtitle = "Deletes your payslips and everything made from them, and removes the app PIN. Your other settings stay."
    const val wipeTitle = "Delete all payslip data?"
    const val wipeDeletedHeading = "Deleted from this phone for good:"
    val wipeDeleted =
        listOf(
            "payslips, their PDFs and your corrections",
            "pay history, insights and letters",
            "Guide notes",
            "Orders Bank entries, orders and scanned pages",
            "your app PIN",
        )
    const val wipeKeptHeading = "Kept:"
    const val wipeKept = "your name, CDA and PAN, Premium, theme, telemetry choice and pinned Guide cards. Backup files you saved elsewhere are not touched."
    const val wipeNoWayBack = "This cannot be undone. To keep a copy, make a backup first."
    const val wipeButton = "Delete Data"
    const val wipeRunning = "Deleting…"
    const val wipeDoneButton = "Done"
    const val wipeDone = "Your payslip data is deleted and the app PIN is off. Your other settings are unchanged."
    const val wipeNothingDeleted = "The data could not be deleted. Nothing was changed. Please try again."
    const val wipePinKept = "Your payslip data is deleted, but the app PIN is still on. Try again, or turn it off under Security & Privacy."
    const val wipeCopyKept = "Your payslip data is deleted. A temporary copy could not be removed; the app tries again the next time it starts."
    const val wipeBusy = "Another task is using your payslips. Nothing was deleted. Please try again in a moment."
}
