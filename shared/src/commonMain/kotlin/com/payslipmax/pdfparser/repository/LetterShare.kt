package com.payslipmax.pdfparser.repository

import com.payslipmax.pdfparser.utils.PdfLetterFormatter
import com.payslipmax.pdfparser.utils.presentLetterPdf
import com.payslipmax.pdfparser.utils.renderLetterPdf

/**
 * Hands one representation letter, as the officer asked, to the platform share sheet as a PDF. The file is plain and private; iOS says when the
 * sheet closes and it is deleted then, Android never says so and it stays until the next letter, a wipe or the next start.
 */
interface LetterShare : PrivateCopy {
    /** [month] names the file, [title] heads the letter and [body] is its text. */
    fun share(
        month: String,
        title: String,
        body: String,
    ): Result<Unit>
}

/** Any trouble with the letter's file or the share sheet; the cause is dropped on purpose because an I/O message can carry a path. */
class LetterShareException : Exception("The letter could not be shared.")

class FileLetterShare(
    private val root: () -> String? = ::privateFileRoot,
    private val render: (title: String, body: String) -> ByteArray = ::renderLetterPdf,
    private val present: (path: String, title: String, onDone: () -> Unit) -> Unit = ::presentLetterPdf,
) : LetterShare {
    override fun share(
        month: String,
        title: String,
        body: String,
    ): Result<Unit> =
        shareThroughPrivateFile(::sweep, {
            val path = "${requireNotNull(folder())}/${PdfLetterFormatter.fileName(month)}"
            writePrivateFile(path, render(title, body))
            present(path, title) { sweep() }
        }, ::LetterShareException)

    override fun sweep(): Boolean = folder()?.let(::deletePrivateFile) ?: true

    private fun folder() = root()?.let { "$it/shared-letters" }
}
