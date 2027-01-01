package com.payslipmax.pdfparser.testing

import com.payslipmax.pdfparser.crypto.CryptoHelper
import com.payslipmax.pdfparser.database.PayslipCorrectionEntity
import com.payslipmax.pdfparser.database.toCorrectionEntity
import com.payslipmax.pdfparser.domain.CorrectionType
import com.payslipmax.pdfparser.domain.EntryCategory
import com.payslipmax.pdfparser.domain.SingleCorrection

/** A month's stored corrections for a test that cares only about amounts: each entry is an edited earning. */
fun Map<String, Double>.toCorrectionEntity(
    dateStr: String,
    password: String = CryptoHelper.getDatabaseSecretKey(),
): PayslipCorrectionEntity =
    map { (key, amount) -> SingleCorrection(key, key, amount, EntryCategory.EARNING, CorrectionType.EDITED, null, null, 0L) }.toCorrectionEntity(dateStr, password)
