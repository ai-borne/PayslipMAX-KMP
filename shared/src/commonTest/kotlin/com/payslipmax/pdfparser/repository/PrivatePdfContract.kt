package com.payslipmax.pdfparser.repository

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * WHY (docs/Plan/17 P10): an opened payslip and a shared letter are plain PDFs. They stayed in the cache for ever, and a name from a restored
 * backup could write over another file of the app, even beside the database. Real files: on Android by `PrivatePdfTest`, on iOS by `PrivatePdfIosTest`.
 */
abstract class PrivatePdfContract {
    /** The app's folder for private copies, and its parent, which no copy may reach. */
    private lateinit var parent: String
    private val root get() = "$parent/cache"
    private val pdf = byteArrayOf(0x25, 0x50, 0x44, 0x46)
    private val opened by lazy { OpenedPdfCopies({ root }) }
    private val presented = mutableListOf<String>()
    private var onDone: () -> Unit = {}
    private val letters by lazy {
        FileLetterShare({ root }, render = { _, _ -> pdf }, present = { path, title, done ->
            presented += "$title at $path"
            onDone = done
        })
    }

    protected abstract fun newFolder(): String

    @BeforeTest
    fun makeTheFolders() {
        parent = newFolder()
        writePrivateFile("$root/other.txt", pdf)
    }

    @AfterTest
    fun removeTheFolders() {
        deletePrivateFile(parent)
    }

    private fun filesIn(folder: String): List<String> =
        privateFileNames(folder).flatMap { name -> filesIn("$folder/$name").ifEmpty { listOf("$folder/$name") } }

    private fun open(name: String) = opened.add(pdf, name).getOrThrow()

    private fun nameOf(path: String) = path.substringAfterLast('/')

    @Test
    fun anUnsafeNameStaysInsideOurOwnFolder() {
        val unsafe = listOf("../escaped.pdf", "../../databases/payslips.db", "..\\escaped.pdf", "/etc/hosts", "08/2024.pdf", "..", ".", "", "   ", "a\u0000b\n.pdf", "x".repeat(5_000), "वेतन".repeat(200))

        unsafe.forEach { name ->
            val path = open(name)
            assertTrue(path.startsWith("$root/") && ".." !in path, "a copy must stay in our folder")
            assertTrue(path in filesIn(root), "the copy is really there")
            assertTrue(path.endsWith(".pdf"), "the iPhone's viewer goes by the ending")
        }

        assertEquals(listOf("cache"), privateFileNames(parent), "nothing was written outside the cache")
    }

    /** The officer sees this name in the viewer. A re-parsed payslip is called "08/2024.pdf", which could not be opened at all on Android. */
    @Test
    fun anOrdinaryNameIsKeptAndAMonthIsStillReadable() {
        assertEquals("05 May 2024.pdf", nameOf(open("05 May 2024.pdf")))
        assertEquals("08_2024.pdf", nameOf(open("08/2024.pdf")))
        assertEquals("PAYSLIP.PDF", nameOf(open("PAYSLIP.PDF")))
        assertEquals("scan.pdf", nameOf(open("scan")))
        assertEquals("payslip.pdf", nameOf(open("")))
    }

    /** WHY: a viewer may still read the first one, and closing one must not delete the other (register item 32). */
    @Test
    fun twoPayslipsWithOneNameAreTwoCopies() {
        val first = open("payslip.pdf")
        val second = open("payslip.pdf")
        assertNotEquals(first, second)

        opened.remove(first)

        assertFalse(first in filesIn(root))
        assertTrue(second in filesIn(root))
    }

    @Test
    fun removeNeverDeletesAFileThatIsNotAnOpenedCopy() {
        opened.remove("$root/other.txt")
        opened.remove("$root/opened/../other.txt")

        assertTrue("$root/other.txt" in filesIn(root))
    }

    @Test
    fun aSweepDeletesTheOpenedCopiesAndThePdfsOlderVersionsLeftAndNothingElse() {
        open("payslip.pdf")
        listOf("05 May 2024.pdf", "PCDA_Representation_02_2031.PDF").forEach { writePrivateFile("$root/$it", pdf) }

        assertTrue(opened.sweep())

        assertEquals(listOf("$root/other.txt"), filesIn(root))
        assertTrue(opened.sweep(), "nothing there is also nothing left")
    }

    @Test
    fun aCopyThatCannotBeWrittenSaysSoWithoutAPath() {
        writePrivateFile("$parent/blocked", pdf) // a file where the folder should be
        val failure = OpenedPdfCopies({ "$parent/blocked" }).add(pdf, "payslip.pdf").exceptionOrNull()

        assertEquals("The PDF could not be opened.", failure?.message)
    }

    @Test
    fun aLetterIsSharedFromOneFileThatTheSheetOrTheNextStartDeletes() {
        assertTrue(letters.share("02/2031", "Subject", "Body").isSuccess)
        val path = filesIn(root).single { it.endsWith(".pdf") }
        assertEquals("PCDA_Representation_02_2031.pdf", nameOf(path))
        assertEquals(listOf("Subject at $path"), presented)

        letters.share("03/2031", "Subject", "Body")
        assertEquals(1, filesIn(root).count { it.endsWith(".pdf") }, "letters never pile up")

        onDone()
        assertEquals(listOf("$root/other.txt"), filesIn(root), "the closed sheet deletes it")

        letters.share("02/2031", "Subject", "Body")
        assertTrue(letters.sweep())
        assertEquals(listOf("$root/other.txt"), filesIn(root))
    }

    /** WHY: on Android the error of a full cache or a missing share sheet closed the app. */
    @Test
    fun aLetterThatCannotBeSharedIsAnAnswerNotACrashAndLeavesNothing() {
        val noSheet = FileLetterShare({ root }, render = { _, _ -> pdf }, present = { _, _, _ -> error("/data/made/up ABCDE1234F") })
        val noPdf = FileLetterShare({ root }, render = { _, _ -> error("/data/made/up ABCDE1234F") }, present = { _, _, _ -> })

        listOf(noSheet, noPdf).forEach { share ->
            val failure = share.share("02/2031", "Subject", "Body").exceptionOrNull()
            assertEquals("The letter could not be shared.", failure?.message)
            assertEquals(listOf("$root/other.txt"), filesIn(root))
        }
    }
}
