package com.payslipmax.pdfparser.ui

import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.insights.OptimizationResult

/** The Tax Planner's figures and the payslip they were worked out from, always the two together. */
data class TaxPlan(
    val payslip: ParsedPayslip,
    val result: OptimizationResult,
)
