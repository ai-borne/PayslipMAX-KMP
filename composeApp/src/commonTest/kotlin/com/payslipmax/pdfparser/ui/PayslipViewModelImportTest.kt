package com.payslipmax.pdfparser.ui

import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.domain.Deductions
import com.payslipmax.pdfparser.domain.DsopFund
import com.payslipmax.pdfparser.domain.Earnings
import com.payslipmax.pdfparser.domain.LedgerBalances
import com.payslipmax.pdfparser.domain.Officer
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.domain.PayslipSummary
import com.payslipmax.pdfparser.domain.TaxAndSavings
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PayslipViewModelImportTest {
    private val testDispatcher = UnconfinedTestDispatcher()

    private lateinit var fakeDao: FakePayslipDao
    private lateinit var fakeParser: FakePdfParser
    private lateinit var repository: PayslipRepository
    private lateinit var viewModel: PayslipViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeDao = FakePayslipDao()
        fakeParser = FakePdfParser()
        repository = PayslipRepository(fakeDao, fakeParser, Dispatchers.Unconfined)
        viewModel = testPayslipViewModel(repository, AppSettingsStore(fakeDao))
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testImportPayslipUpdatesBothSelectedAndPayslipsListImmediately() =
        runTest {
            // A month already on screen: the list observer keeps it selected, so only the import itself can move the selection.
            fakeDao.insertPayslip(createMockPayslip("01/2016").toEncryptedEntity())
            val importedPayslip = createMockPayslip("03/2017")
            fakeParser.result = Result.success(importedPayslip)

            viewModel.importPayslip("dummyBytes".encodeToByteArray(), "", "payslip.pdf")

            val state = viewModel.uiState.value
            assertEquals(importedPayslip, viewModel.shownMonth)
            assertTrue(viewModel.shownList.any { it.dateStr == "03/2017" }, "the shown list must contain imported payslip immediately")

            val months2017 = viewModel.getMonthsForYear(2017)
            assertEquals(1, months2017.size, "getMonthsForYear(2017) must return the imported payslip immediately")
            assertEquals("Month_3", months2017[0].monthName)
        }

    /** WHY: a retry that works must not leave the message of the attempt before it. */
    @Test
    fun aNewImportClearsTheErrorOfTheFailedOneBefore() =
        runTest {
            failAnImport()
            fakeParser.result = Result.success(createMockPayslip("03/2017"))

            viewModel.importPayslip(byteArrayOf(1), "", "payslip.pdf")

            assertNull(viewModel.uiState.value.importError)
        }

    /** WHY: opening the import dialog is a fresh start. */
    @Test
    fun openingTheImportDialogClearsTheErrorOfAnEarlierImport() =
        runTest {
            failAnImport()

            viewModel.startImport()

            assertNull(viewModel.uiState.value.importError)
        }

    private fun failAnImport() {
        fakeParser.result = Result.failure(Exception("Invalid Password"))
        viewModel.importPayslip(byteArrayOf(1), "", "payslip.pdf")
        assertNotNull(viewModel.uiState.value.importError)
    }

    private fun createMockPayslip(dateStr: String) =
        dateStr.split("/").let { split ->
            val month = split[0].toInt()
            val year = split[1].toInt()
            ParsedPayslip(
                file = "payslip_$dateStr.pdf", year = year, monthNum = month, monthName = "Month_$month", dateStr = dateStr,
                officer = Officer("Name", "Acc", "PAN"),
                earnings = Earnings(100.0, 10.0, 10.0, 10.0, 10.0, 10.0, 10.0, 10.0),
                deductions = Deductions(10.0, 10.0, 10.0, 10.0, 10.0, 10.0, 10.0, 10.0),
                ledgerBalances = LedgerBalances(0.0, 0.0, 0.0, 0.0),
                summary = PayslipSummary(100.0, 80.0, 20.0),
                taxAndSavings =
                    TaxAndSavings(
                        grossSalaryYtd = 1000.0,
                        totalTaxableIncome = 900.0,
                        standardDeduction = 50.0,
                        netTaxableIncome = 850.0,
                        totalTaxPayable = 100.0,
                        taxDeductedYtd = 80.0,
                        cessDeductedYtd = 20.0,
                        dsopFund = DsopFund(100.0, 10.0, 0.0, 0.0, 0.0, 110.0),
                    ),
            )
        }
}
