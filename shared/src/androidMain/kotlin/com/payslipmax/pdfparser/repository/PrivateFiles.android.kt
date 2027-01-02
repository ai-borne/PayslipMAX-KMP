package com.payslipmax.pdfparser.repository

import com.payslipmax.pdfparser.crypto.ContextHolder
import com.payslipmax.pdfparser.part2.pages.MlKitScanSource
import java.io.File
import java.nio.file.Files

internal actual fun privateFileRoot(): String? = ContextHolder.context?.cacheDir?.path

internal actual fun writePrivateFile(
    path: String,
    bytes: ByteArray,
) {
    val file = File(path)
    file.parentFile?.mkdirs()
    file.writeBytes(bytes)
}

internal actual fun deletePrivateFile(path: String): Boolean {
    val file = File(path)
    remove(file)
    return !file.exists()
}

/** A link is removed, never followed. */
private fun remove(file: File) {
    if (!Files.isSymbolicLink(file.toPath())) file.listFiles().orEmpty().forEach(::remove)
    file.delete()
}

internal actual fun privateFileNames(folder: String): List<String> = File(folder).list().orEmpty().toList()

internal actual fun platformLeftovers(): List<PrivateCopy> = listOf(LeftoverScans())

/** The pages Google's document scanner leaves in its own folder of our cache. While the app runs `AndroidPageScanner` deletes them; this is for the rest. */
internal class LeftoverScans(
    private val root: () -> String? = ::privateFileRoot,
) : PrivateCopy {
    /** Empties the folder and leaves it, as `AndroidPageScanner` does: it is the scanner's. */
    override fun sweep(): Boolean {
        val folder = "${root() ?: return true}/${MlKitScanSource.OUTPUT_DIR}"
        return privateFileNames(folder).map { deletePrivateFile("$folder/$it") }.all { it }
    }
}
