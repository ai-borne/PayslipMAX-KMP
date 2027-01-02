package com.payslipmax.pdfparser.repository

import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Owns the private copies of stored payslip PDFs that a PDF viewer reads (docs/Plan/17 P10). Each copy has a folder of its own, so two payslips
 * with one name never share a file and closing one cannot delete the other.
 */
class OpenedPdfCopies(
    private val root: () -> String? = ::privateFileRoot,
) : PrivateCopy {
    /** Writes [pdf] under a safe form of [name] and returns the file's path. */
    @OptIn(ExperimentalUuidApi::class)
    fun add(
        pdf: ByteArray,
        name: String,
    ): Result<String> =
        try {
            val path = "${requireNotNull(folder())}/${Uuid.random()}/${safePdfName(name)}"
            writePrivateFile(path, pdf)
            Result.success(path)
        } catch (e: Exception) {
            Result.failure(OpenedPdfException())
        }

    /** Deletes the copy at [path], once its viewer has closed. Any other path is left alone. */
    fun remove(path: String) {
        val copy = path.removePrefix("${folder() ?: return}/").takeIf { it != path }?.substringBefore('/') ?: return
        if (copy.isNotEmpty() && copy != "." && copy != "..") deletePrivateFile("${folder()}/$copy")
    }

    /** Versions up to 1.6.5 left the copies, and the shared letters, as `*.pdf` directly in the [root]; those go too. */
    override fun sweep(): Boolean {
        val root = root() ?: return true
        val old = privateFileNames(root).filter { it.endsWith(PDF, ignoreCase = true) }
        return (old + FOLDER).map { deletePrivateFile("$root/$it") }.all { it }
    }

    private fun folder() = root()?.let { "$it/$FOLDER" }

    private companion object {
        const val FOLDER = "opened-pdfs"
    }
}

/** Any trouble with the copy; the cause is dropped on purpose because an I/O message carries the path, and the path the payslip's name. */
class OpenedPdfException : Exception("The PDF could not be opened.")

private const val PDF = ".pdf"
private const val MAX_NAME_LENGTH = 60

/**
 * [name] as one harmless file name that a viewer recognises as a PDF. It comes from the payslip's stored source name, so from the officer's own
 * file, a restored backup or a re-parse, which calls it "08/2024.pdf".
 */
internal fun safePdfName(name: String): String {
    val flat = name.replace('/', '_').replace('\\', '_').filterNot { it.isISOControl() }
    val isPdf = flat.endsWith(PDF, ignoreCase = true)
    val ending = if (isPdf) flat.takeLast(PDF.length) else PDF
    val stem = (if (isPdf) flat.dropLast(PDF.length) else flat).trimStart('.', '_', ' ').take(MAX_NAME_LENGTH)
    // A cut in the middle of a character pair leaves half a character, which a file system may refuse.
    val whole = if (stem.lastOrNull()?.isHighSurrogate() == true) stem.dropLast(1) else stem
    return whole.trimEnd().ifEmpty { "payslip" } + ending
}
