package com.payslipmax.pdfparser.repository

import com.payslipmax.pdfparser.domain.CorrectionType
import com.payslipmax.pdfparser.domain.EntryCategory
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.domain.PayslipSummary
import com.payslipmax.pdfparser.domain.SingleCorrection
import com.payslipmax.pdfparser.parser.PdfParser
import com.payslipmax.pdfparser.testing.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.*

/**
 * Covers [PayslipRepository.reparseAllPayslips]: the maintenance action that re-runs every stored
 * payslip's saved PDF bytes through the *current* parser and overwrites the stale stored result,
 * so a parser fix reaches payslips that were already imported before the fix landed (importPayslip
 * only ever parses once, at import time).
 */
class PayslipRepositoryReparseTest {
    private lateinit var fakeDao: FakePayslipDao
    private lateinit var fakeParser: FakePdfParser
    private lateinit var repository: PayslipRepository

    @BeforeTest
    fun setUp() {
        fakeDao = FakePayslipDao()
        fakeParser = FakePdfParser()
        repository = PayslipRepository(fakeDao, fakeParser, kotlinx.coroutines.Dispatchers.Unconfined)
    }

    @Test
    fun testReparseOverwritesStaleStoredResult() =
        runTest {
            // Import under the "old, buggy" parser behavior.
            val stale = createMockPayslip("03/2025").copy(summary = PayslipSummary(1.0, 1.0, 0.0))
            fakeParser.result = Result.success(stale)
            repository.importPayslip(byteArrayOf(1, 2, 3), "535d04", "03 Mar 2025.pdf")
            assertEquals(1.0, repository.getPayslipByDate("03/2025")?.summary?.grossPay)

            // Simulate a parser fix: the same stored PDF bytes now parse correctly.
            val fixed = createMockPayslip("03/2025").copy(summary = PayslipSummary(271739.0, 96432.0, 175307.0))
            fakeParser.resultsByFilename = mapOf("03/2025.pdf" to Result.success(fixed))

            val summary = repository.reparseAllPayslips("535d04")

            assertEquals(1, summary.total)
            assertEquals(1, summary.succeeded)
            assertTrue(summary.failedDates.isEmpty())
            assertEquals(271739.0, repository.getPayslipByDate("03/2025")?.summary?.grossPay)
        }

    @Test
    fun testReparseLeavesRecordUntouchedOnFailure() =
        runTest {
            val original = createMockPayslip("05/2024")
            fakeParser.result = Result.success(original)
            repository.importPayslip(byteArrayOf(9, 9), "535d04", "05 May 2024.pdf")

            // Wrong password (or any parse failure) on the bulk re-parse pass.
            fakeParser.resultsByFilename = mapOf("05/2024.pdf" to Result.failure(Exception("Incorrect password")))

            val summary = repository.reparseAllPayslips("wrong-password")

            assertEquals(1, summary.total)
            assertEquals(0, summary.succeeded)
            assertEquals(listOf("05/2024"), summary.failedDates)
            // The original stored record must survive untouched — no data loss on failure.
            assertEquals(original, repository.getPayslipByDate("05/2024"))
        }

    @Test
    fun testReparseHandlesMixedSuccessAndFailureAcrossMultiplePayslips() =
        runTest {
            fakeParser.result = Result.success(createMockPayslip("01/2023"))
            repository.importPayslip(byteArrayOf(1), "535d04", "01 Jan 2023.pdf")
            fakeParser.result = Result.success(createMockPayslip("02/2023"))
            repository.importPayslip(byteArrayOf(2), "535d04", "02 Feb 2023.pdf")

            val fixedJan = createMockPayslip("01/2023").copy(summary = PayslipSummary(500.0, 100.0, 400.0))
            fakeParser.resultsByFilename =
                mapOf(
                    "01/2023.pdf" to Result.success(fixedJan),
                    "02/2023.pdf" to Result.failure(Exception("still broken")),
                )

            val summary = repository.reparseAllPayslips("535d04")

            assertEquals(2, summary.total)
            assertEquals(1, summary.succeeded)
            assertEquals(listOf("02/2023"), summary.failedDates)
            assertEquals(500.0, repository.getPayslipByDate("01/2023")?.summary?.grossPay)
            assertEquals("02/2023", repository.getPayslipByDate("02/2023")?.dateStr)
        }

    /** WHY (docs/Plan/17 P10): the officer typed these figures; a re-parse replaces only what the app read from the PDF. */
    @Test
    fun theOfficersCorrectionsSurviveAReparseAndAWrongPassword() =
        runTest {
            val stored = createMockPayslip("03/2025")
            fakeParser.result = Result.success(stored)
            repository.importPayslip(byteArrayOf(1), "pw", "03 Mar 2025.pdf")
            val raised = SingleCorrection("basicPay", "BPAY", 160_000.0, EntryCategory.EARNING, CorrectionType.EDITED, null, null, 0L)
            repository.saveAllCorrections("03/2025", listOf(raised))

            fakeParser.result = Result.failure(Exception("Incorrect password"))
            repository.reparseAllPayslips("wrong")
            assertEquals(160_000.0, repository.getPayslipByDate("03/2025")?.earnings?.basicPay)

            val fixed = stored.copy(summary = PayslipSummary(500.0, 100.0, 400.0))
            fakeParser.result = Result.success(fixed)
            repository.reparseAllPayslips("pw")

            val shown = repository.getPayslipByDate("03/2025")
            assertEquals(160_000.0, shown?.earnings?.basicPay)
            assertEquals(500.0, shown?.summary?.grossPay, "premise: the re-parse did replace the payslip")
        }

    @Test
    fun testReparseWithNoStoredPayslipsReturnsEmptySummary() =
        runTest {
            val summary = repository.reparseAllPayslips("535d04")
            assertEquals(0, summary.total)
            assertEquals(0, summary.succeeded)
            assertTrue(summary.failedDates.isEmpty())
            assertTrue(repository.getAllPayslips().first().isEmpty())
        }

    /** Deletes [month] while the password is being tried on it, as an officer can while a long re-parse runs. */
    private fun deletesWhileParsing(month: String) =
        object : PdfParser by fakeParser {
            override suspend fun decryptAndParse(
                pdfBytes: ByteArray,
                password: String,
                filename: String,
            ): Result<ParsedPayslip> {
                if (month in filename) repository.deletePayslip(month)
                return fakeParser.decryptAndParse(pdfBytes, password, filename)
            }
        }

    /** WHY (docs/Plan/17 P10): the re-parse had read the PDFs before, and wrote the deleted month back. */
    @Test
    fun aMonthDeletedDuringAReparseStaysDeleted() =
        runTest {
            val (january, february) = listOf("01/2023", "02/2023").map { createMockPayslip(it) }
            listOf(january, february).forEach { repository.savePayslip(it, byteArrayOf(1)) }
            fakeParser.resultsByFilename = mapOf("01/2023.pdf" to Result.success(january), "02/2023.pdf" to Result.success(february))

            val summary = PayslipRepository(fakeDao, deletesWhileParsing("01/2023"), kotlinx.coroutines.Dispatchers.Unconfined).reparseAllPayslips("pw")

            assertEquals(listOf("02/2023"), repository.getAllPayslips().first().map { it.dateStr })
            assertEquals(ReparseSummary(total = 1, succeeded = 1, failedDates = emptyList()), summary, "a deleted month is neither read nor failed")
        }
}
