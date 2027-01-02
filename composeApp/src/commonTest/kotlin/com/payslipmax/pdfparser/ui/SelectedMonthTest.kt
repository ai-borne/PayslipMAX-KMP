package com.payslipmax.pdfparser.ui

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.crypto.CryptoHelper
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.insights.WealthOptimizationEngine
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.SyntheticMonths
import com.payslipmax.pdfparser.testing.WatchedPayslipsDao
import com.payslipmax.pdfparser.ui.theme.AppStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** WHY (docs/Plan/17 P7): which month the whole app shows, and what is calculated from it, must not change when its owner changes. */
@OptIn(ExperimentalCoroutinesApi::class)
class SelectedMonthTest {
    private val stored = FakePayslipDao()
    private val dao = WatchedPayslipsDao(stored)
    private val parser = FakePdfParser()
    private lateinit var viewModel: PayslipViewModel

    private val may2023 = SyntheticMonths.payslip(2023, 5, dsopBalance = 1_100_000.0, pan = OWN_PAN)
    private val november2023 = SyntheticMonths.payslip(2023, 11, dsopBalance = 1_500_000.0, pan = OWN_PAN)
    private val august2024 = SyntheticMonths.payslip(2024, 8, dsopBalance = 2_200_000.0, pan = OWN_PAN)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() {
        viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    private suspend fun startAppWith(vararg payslips: ParsedPayslip) {
        payslips.forEach { stored.insertPayslip(it.toEncryptedEntity()) }
        viewModel = testPayslipViewModel(PayslipRepository(dao, parser, Dispatchers.Unconfined), AppSettingsStore(dao))
    }

    private fun import(payslip: ParsedPayslip) {
        parser.result = Result.success(payslip)
        viewModel.onFilePicked(PDF, "payslip.pdf")
    }

    private fun assertTaxIsForTheShownMonth() = assertEquals(WealthOptimizationEngine.analyzeLedger(viewModel.shownList, viewModel.shownMonth), viewModel.shownTax)

    @Test
    fun theAppOpensOnTheLatestMonthWhateverOrderTheyWereStoredIn() =
        runTest {
            startAppWith(august2024, may2023, november2023)

            assertEquals(listOf("05/2023", "11/2023", "08/2024"), viewModel.shownList.map { it.dateStr })
            assertEquals("08/2024", viewModel.shownMonth?.dateStr)
        }

    @Test
    fun deletingTheChosenMonthFromTheMiddleShowsTheLatestOne() =
        runTest {
            startAppWith(may2023, november2023, august2024)
            viewModel.selectByYearMonth(2023, 11)

            viewModel.deletePayslip("11/2023")

            assertEquals("08/2024", viewModel.shownMonth?.dateStr)
            assertEquals(listOf("05/2023", "08/2024"), viewModel.shownList.map { it.dateStr })
        }

    @Test
    fun importingAnOlderMonthShowsThatMonthNotTheLatest() =
        runTest {
            startAppWith(may2023, august2024)

            import(november2023)

            assertEquals("11/2023", viewModel.shownMonth?.dateStr)
        }

    @Test
    fun theTaxResultIsAlwaysForTheShownMonth() =
        runTest {
            startAppWith(may2023, november2023, august2024)
            assertTaxIsForTheShownMonth()
            val forAugust = assertNotNull(viewModel.shownTax)

            viewModel.selectByYearMonth(2023, 5)
            assertTaxIsForTheShownMonth()
            assertNotEquals(forAugust, viewModel.shownTax, "another financial year")

            viewModel.deletePayslip("05/2023")
            assertTaxIsForTheShownMonth()
        }

    @Test
    fun deletingEverythingLeavesNoMonthAndTheNextImportStartsAfresh() =
        runTest {
            startAppWith(may2023, august2024)
            viewModel.selectByYearMonth(2023, 5)

            viewModel.repository.clearAll()
            assertTrue(viewModel.shownList.isEmpty())
            assertNull(viewModel.shownMonth)
            assertNull(viewModel.shownTax)

            import(november2023)
            assertEquals(listOf("11/2023"), viewModel.shownList.map { it.dateStr })
            assertEquals("11/2023", viewModel.shownMonth?.dateStr)
        }

    /** D1: with no PAN typed, the stored payslips prove ownership. While they are still being read nothing proves it, so the PIN stays. */
    @Test
    fun forgotPinIsRefusedWhileThePayslipsAreStillBeingRead() =
        runTest {
            val pinHash = CryptoHelper.sha256("1234")
            stored.insertSettings(AppSettingsEntity(isLockEnabled = true, appPinHash = pinHash))
            dao.holdBack()
            startAppWith(august2024)
            parser.result = Result.success(august2024)
            var answer: Result<Unit>? = null

            viewModel.resetPinWithPdf(PDF, "pw") { answer = it }

            assertEquals(AppStrings.lockScreenResetErrorNoKnownPan, answer?.exceptionOrNull()?.message)
            assertTrue(viewModel.uiState.value.isAppLocked)
            assertEquals(pinHash, stored.getSettings()?.appPinHash)

            dao.answer()
            viewModel.resetPinWithPdf(PDF, "pw") { answer = it }
            assertTrue(assertNotNull(answer).isSuccess, "the same PDF is the owner's once the payslips are read")
        }

    private companion object {
        const val OWN_PAN = "ABCPE1234F"
        val PDF = byteArrayOf(0x25, 0x50, 0x44, 0x46)
    }
}
