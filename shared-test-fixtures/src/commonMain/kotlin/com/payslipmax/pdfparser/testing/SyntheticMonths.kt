package com.payslipmax.pdfparser.testing

import com.payslipmax.pdfparser.domain.DsopFund
import com.payslipmax.pdfparser.domain.Officer
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.domain.PayslipSummary
import com.payslipmax.pdfparser.domain.TaxAndSavings

/**
 * Made-up payslips whose every figure tells the month apart, for tests of "which month does this screen show" (docs/Plan/17 P7).
 * [payslip]'s DSOP balance is the figure Dashboard and both retirement screens print; change it to play a re-parse or another backup.
 */
object SyntheticMonths {
    private val NAMES =
        listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

    fun payslip(
        year: Int,
        month: Int,
        dsopBalance: Double,
        netPay: Double = dsopBalance / 2,
        pan: String = "",
    ): ParsedPayslip =
        SyntheticLeaveAccumulation.payslip(year, month).copy(
            monthName = NAMES[month - 1],
            officer = Officer("Test Officer", "00/000/000000X", pan),
            summary = PayslipSummary(grossPay = netPay * 2, totalDeductions = netPay, netRemittance = netPay),
            taxAndSavings = TaxAndSavings(dsopFund = DsopFund(closingBalance = dsopBalance)),
        )
}
