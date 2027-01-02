package com.payslipmax.pdfparser.ui

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.database.BackupRows
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.domain.CorrectionType
import com.payslipmax.pdfparser.domain.EntryCategory
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.domain.SingleCorrection
import com.payslipmax.pdfparser.insights.EngineResult
import com.payslipmax.pdfparser.insights.WealthOptimizationEngine
import com.payslipmax.pdfparser.rating.RatingPromptManager
import com.payslipmax.pdfparser.rating.RatingPromptStorage
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.FinancialIntelligenceRepository
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.SyntheticMonths
import com.payslipmax.pdfparser.testing.WatchedPayslipsDao
import com.payslipmax.pdfparser.ui.corrections.testCorrections
import com.payslipmax.pdfparser.ui.datatools.TestDataTools
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * WHY (docs/Plan/17, B3 and B4): the chosen month used to be a stored copy of a payslip, so it kept old figures, or a month that was gone,
 * after the stored payslips changed. And every saved correction left one more reader decrypting all payslips.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CurrentFiguresTest {
    private val stored = FakePayslipDao()
    private val dao = WatchedPayslipsDao(stored)
    private val parser = FakePdfParser()
    private val repository = PayslipRepository(dao, parser, Dispatchers.Unconfined)
    private lateinit var viewModel: PayslipViewModel

    private val may2023 = SyntheticMonths.payslip(2023, 5, dsopBalance = 1_100_000.0)
    private val august2024 = SyntheticMonths.payslip(2024, 8, dsopBalance = 2_200_000.0)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() {
        viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    private suspend fun startAppWith(
        vararg payslips: ParsedPayslip,
        audit: FinancialIntelligenceRepository? = null,
        rating: RatingPromptManager = RatingPromptManager(),
    ) {
        payslips.forEach { repository.savePayslip(it, PDF) }
        viewModel = testPayslipViewModel(repository, AppSettingsStore(dao), audit, ratingPromptManager = rating)
    }

    private fun import(payslip: ParsedPayslip) {
        parser.result = Result.success(payslip)
        viewModel.onFilePicked(PDF, "payslip.pdf")
    }

    private fun assertEverythingShowsWhatIsStored(month: String) {
        val shown = viewModel.shownList.single { it.dateStr == month }
        assertEquals(shown, viewModel.shownMonth)
        assertEquals(WealthOptimizationEngine.analyzeLedger(viewModel.shownList, shown), viewModel.shownTax)
    }

    @Test
    fun savingCorrectionsNeverAddsAReader() =
        runTest {
            startAppWith(may2023, august2024)
            assertEquals(1, dao.readers)

            val corrections = viewModel.testCorrections()
            repeat(3) {
                corrections.start("08/2024")
                corrections.save()
            }

            assertEquals(1, dao.readers)
        }

    @Test
    fun aReparseReachesTheChosenMonthAndItsTaxResult() =
        runTest {
            startAppWith(may2023, august2024)
            val fixed = SyntheticMonths.payslip(2024, 8, dsopBalance = 2_500_000.0)
            parser.resultsByFilename = mapOf("08/2024.pdf" to Result.success(fixed))

            TestDataTools(repository, AppSettingsStore(dao)).reparse(viewModel).reparse("pw")

            assertEquals(2_500_000.0, viewModel.shownMonth?.taxAndSavings?.dsopFund?.closingBalance)
            assertEverythingShowsWhatIsStored("08/2024")
        }

    @Test
    fun aReplaceWithoutTheChosenMonthShowsTheLatestMonthThereIs() =
        runTest {
            startAppWith(august2024)

            stored.replaceWithBackup(BackupRows(listOf(may2023.toEncryptedEntity()), emptyList()), AppSettingsEntity())

            assertEquals("05/2023", viewModel.shownMonth?.dateStr)
            assertEverythingShowsWhatIsStored("05/2023")
        }

    @Test
    fun aMonthImportedAgainKeepsTheOfficersCorrections() =
        runTest {
            startAppWith(may2023, august2024)
            val raised = SingleCorrection("basicPay", "BPAY", 160_000.0, EntryCategory.EARNING, CorrectionType.EDITED, null, null, 0L)
            viewModel.testCorrections().fixOneField("08/2024", raised)
            assertEquals(160_000.0, viewModel.shownMonth?.earnings?.basicPay, "premise: the correction is shown")

            import(august2024)

            assertEquals(160_000.0, viewModel.shownMonth?.earnings?.basicPay)
            assertEverythingShowsWhatIsStored("08/2024")
        }

    /** WHY (owner decision Q4): on a phone the new month is in the list before its audit ends; asked only then, "is it new?" is always no. */
    @Test
    fun aNewMonthStillCountsForTheRatingWhenItsAuditIsSlow() =
        runTest {
            val rating = CountingRatingStorage()
            val slowAudit =
                object : FinancialIntelligenceRepository(stored, Dispatchers.Unconfined) {
                    override suspend fun processPayslipAndRunAnalysis(payslip: ParsedPayslip): EngineResult {
                        delay(100)
                        return super.processPayslipAndRunAnalysis(payslip)
                    }
                }
            startAppWith(may2023, audit = slowAudit, rating = RatingPromptManager(rating))

            import(august2024)
            advanceUntilIdle()
            viewModel.maybePromptForRating(august2024)

            assertEquals(1, rating.cleanSuccesses)
        }

    /** WHY (owner decision Q3): the payslip is already saved when the audit runs, so a failing audit must not fail the import or stop the app. */
    @Test
    fun anAuditThatFailsAfterAnImportStillShowsTheImportedMonth() =
        runTest {
            val broken =
                object : FinancialIntelligenceRepository(stored, Dispatchers.Unconfined) {
                    override suspend fun processPayslipAndRunAnalysis(payslip: ParsedPayslip): EngineResult = throw IllegalStateException("audit")
                }
            startAppWith(may2023, audit = broken)

            import(august2024)

            assertIs<ImportUiState.Success>(viewModel.uiState.value.importUiState)
            assertEquals("08/2024", viewModel.shownMonth?.dateStr)
        }

    private class CountingRatingStorage : RatingPromptStorage {
        var cleanSuccesses = 0
            private set

        override fun getCleanSuccessCount() = cleanSuccesses

        override fun saveCleanSuccessCount(count: Int) {
            cleanSuccesses = count
        }

        override fun getLastPromptTimestampMs(): Long? = null

        override fun saveLastPromptTimestampMs(timestampMs: Long) = Unit

        override fun getHasEverPrompted() = false

        override fun saveHasEverPrompted(hasPrompted: Boolean) = Unit
    }

    private companion object {
        val PDF = byteArrayOf(0x25, 0x50, 0x44, 0x46)
    }
}
