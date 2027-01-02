package com.payslipmax.pdfparser.testing

import com.payslipmax.pdfparser.domain.ParsedPayslip

/**
 * Made-up payslips whose audit writes one letter: January to June 2018, with no transport allowance in March. April pays the old rate again, so
 * March is proven short (the same case as `FinancialIntelligenceRebuildTest`).
 */
object SyntheticLetters {
    const val LETTER_MONTH = "03/2018"
    private const val TPTA = 3600.0 * 1.17

    val months: List<ParsedPayslip> = (1..6).map { slip(it, tpta = if (it == 3) 0.0 else TPTA) }

    /** March as a better parser reads it: the allowance was paid, so there is nothing to claim. */
    val marchAsPaid: ParsedPayslip = slip(3, TPTA)

    private fun slip(
        month: Int,
        tpta: Double,
    ): ParsedPayslip {
        val payslip = SyntheticMonths.payslip(2018, month, dsopBalance = 900_000.0 + month)
        return payslip.copy(
            earnings = payslip.earnings.copy(basicPay = 85_300.0, militaryServicePay = 15_500.0, dearnessAllowance = 17_136.0, transportAllowance = tpta),
        )
    }
}
