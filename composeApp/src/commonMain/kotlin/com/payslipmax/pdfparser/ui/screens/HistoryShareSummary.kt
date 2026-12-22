package com.payslipmax.pdfparser.ui.screens

import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.ui.theme.AppStrings
import com.payslipmax.pdfparser.ui.theme.HistoryShareStrings

/**
 * The text History > Share Summary hands to the platform share sheet: the month and the three totals, nothing else. It is built here, once,
 * for both platforms (SSOT); only the platform's share call differs. The officer's name, PAN, account number and the file name are never
 * read, so they cannot leave the device through this path (pinned by `HistoryShareSummaryTest`).
 */
object HistoryShareSummary {
    fun text(payslip: ParsedPayslip): String {
        val totals = payslip.summary
        return listOf(
            HistoryShareStrings.heading(payslip.monthName, payslip.year),
            "${AppStrings.historyGrossPayLabel}: ${formatCurrency(totals.grossPay)}",
            "${HistoryShareStrings.deductionsLabel}: ${formatCurrency(totals.totalDeductions)}",
            "${AppStrings.historyNetTakeHomeLabel}: ${formatCurrency(totals.netRemittance)}",
        ).joinToString("\n")
    }
}
