package com.payslipmax.pdfparser.ui.theme

/** Copy for History > Share Summary. Every constant must be used: `UiResourceUsageSourceTest` rejects unused ones. */
object HistoryShareStrings {
    const val chooserTitle = "Share payslip summary"
    const val deductionsLabel = "Total deductions"

    fun heading(
        monthName: String,
        year: Int,
    ): String = "PayslipMax summary: $monthName $year"
}
