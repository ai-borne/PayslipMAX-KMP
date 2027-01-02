package com.payslipmax.pdfparser.testing

import com.payslipmax.pdfparser.repository.LetterShare
import com.payslipmax.pdfparser.repository.LetterShareException

/** Takes letters in place of the phone's share sheet. */
class FakeLetterShare : LetterShare {
    /** The months of the letters that were shared. */
    val shared = mutableListOf<String>()
    var isBroken = false

    override fun share(
        month: String,
        title: String,
        body: String,
    ): Result<Unit> = if (isBroken) Result.failure(LetterShareException()) else Result.success(Unit).also { shared += month }

    override fun sweep(): Boolean = true
}
