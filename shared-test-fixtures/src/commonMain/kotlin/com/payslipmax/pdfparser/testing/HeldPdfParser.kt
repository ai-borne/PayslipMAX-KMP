package com.payslipmax.pdfparser.testing

import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.parser.PdfParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

/** [parser] that reads no PDF until [release], so a test can act while an import or a re-parse is running (docs/Plan/17 P10). */
class HeldPdfParser(
    val parser: FakePdfParser = FakePdfParser(),
) : PdfParser by parser {
    private val isHeld = MutableStateFlow(true)

    /** The passwords it was given, oldest first. */
    val passwords = mutableListOf<String>()

    fun release() {
        isHeld.value = false
    }

    override suspend fun decryptAndParse(
        pdfBytes: ByteArray,
        password: String,
        filename: String,
    ): Result<ParsedPayslip> {
        passwords += password
        isHeld.first { !it }
        return parser.decryptAndParse(pdfBytes, password, filename)
    }
}
