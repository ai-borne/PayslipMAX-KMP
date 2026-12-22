package com.payslipmax.pdfparser.ui.screens

import com.payslipmax.pdfparser.domain.Deductions
import com.payslipmax.pdfparser.domain.Earnings
import com.payslipmax.pdfparser.domain.LedgerBalances
import com.payslipmax.pdfparser.domain.Officer
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.domain.PayslipSummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * What History > Share Summary sends. The text leaves the device the moment the user picks an app, so the contract that matters is what
 * it must never carry: identity (name, PAN, account) and the file name, which is often the officer's own naming.
 */
class HistoryShareSummaryTest {
    private val payslip =
        ParsedPayslip(
            file = "SENTINEL_FILE_NAME.pdf",
            year = 2024,
            monthNum = 8,
            monthName = "August",
            dateStr = "08/2024",
            officer = Officer("SENTINEL OFFICER NAME", "SENTINEL-ACCOUNT-1234", "SENTINELPAN9Z"),
            earnings = Earnings(basicPay = 100000.0),
            deductions = Deductions(),
            ledgerBalances = LedgerBalances(),
            summary = PayslipSummary(grossPay = 123456.0, totalDeductions = 23456.0, netRemittance = 100000.0),
            taxAndSavings = null,
        )

    @Test
    fun theTextNamesTheMonthAndCarriesGrossDeductionsAndNet() {
        val text = HistoryShareSummary.text(payslip)

        assertTrue("August 2024" in text, "the recipient must know which month this is: $text")
        assertTrue(formatCurrency(123456.0) in text, "gross pay: $text")
        assertTrue(formatCurrency(23456.0) in text, "total deductions: $text")
        assertTrue(formatCurrency(100000.0) in text, "net take-home: $text")
    }

    @Test
    fun theTextNeverCarriesIdentityOrTheFileName() {
        val text = HistoryShareSummary.text(payslip)

        listOf("SENTINEL OFFICER NAME", "SENTINEL-ACCOUNT-1234", "SENTINELPAN9Z", "SENTINEL_FILE_NAME").forEach {
            assertFalse(it in text, "a summary must not leak '$it': $text")
        }
    }

    @Test
    fun theTextIsBuiltFromTheSummaryTotalsNotFromARecomputation() {
        // One source of truth: the parsed totals (already validated by the parser) are what the History row shows, so they are what is shared.
        val odd = payslip.copy(summary = PayslipSummary(grossPay = 1.0, totalDeductions = 5.0, netRemittance = 7.0))

        assertTrue(formatCurrency(7.0) in HistoryShareSummary.text(odd))
        assertEquals(HistoryShareSummary.text(odd), HistoryShareSummary.text(odd), "the same payslip always gives the same text")
    }
}
