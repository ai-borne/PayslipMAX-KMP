package com.payslipmax.pdfparser.repository

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** On Android's file system (docs/Plan/17 P10). */
class PrivatePdfTest : PrivatePdfContract() {
    override fun newFolder(): String = Files.createTempDirectory("private-pdf").toFile().path

    /** WHY: the scanner's pages were swept only when the Orders Bank was opened, so a wipe left plain pictures of orders. */
    @Test
    fun theScannersLeftoversGoAndALinkIsNotFollowed() {
        val cache = Files.createTempDirectory("scans").toFile()
        val scans = File(cache, "mlkit_docscan_ui_client").apply { mkdirs() }
        File(scans, "page.jpg").writeBytes(byteArrayOf(1))
        val outside = File(cache, "outside").apply { mkdirs() }
        File(outside, "keep.txt").writeBytes(byteArrayOf(1))
        Files.createSymbolicLink(File(scans, "link").toPath(), outside.toPath())

        assertTrue(LeftoverScans { cache.path }.sweep())

        assertEquals(emptyList(), scans.list().orEmpty().toList())
        assertTrue(File(outside, "keep.txt").exists())
        deletePrivateFile(cache.path)
    }
}
