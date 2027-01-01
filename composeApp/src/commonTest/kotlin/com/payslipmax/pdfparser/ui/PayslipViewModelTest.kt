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
import com.payslipmax.pdfparser.repository.StoredPayslips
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
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PayslipViewModelTest {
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
    fun testInitialState() {
        val state = viewModel.uiState.value
        assertTrue(viewModel.shownList.isEmpty())
        assertNull(viewModel.shownMonth)
        assertFalse(state.isLoading) // Ends up false after immediate fake Dao collection
        assertNull(state.error)
        assertEquals(ImportUiState.Idle, state.importUiState)
    }

    /** "Not read yet" has its own flags: nothing is busy, nothing is known about the payslips, and the app may not show them before the lock is read. */
    @Test
    fun testUiStateDefaultValues() {
        val state = PayslipUiState()
        assertFalse(state.isLoading)
        assertFalse(state.isLockSettingRead)
        assertNull(state.error)
        assertEquals(ImportUiState.Idle, state.importUiState)
        assertFalse(StoredPayslips().isLoaded)
        assertNull(StoredPayslips().selected)
    }

    @Test
    fun testObservePayslipsUpdatesState() =
        runTest {
            val mockPayslip = createMockPayslip("08/2024")
            fakeDao.insertPayslip(mockPayslip.toEncryptedEntity())

            // The store's reading is active due to UnconfinedTestDispatcher.
            // Inserting into fakeDao should immediately trigger updates in UI state.
            val state = viewModel.uiState.value
            assertEquals(1, viewModel.shownList.size)
            assertEquals(mockPayslip, viewModel.shownMonth)
            assertNotNull(viewModel.shownTax)
        }

    @Test
    fun testTaxOptimizationResultNullWhenEmpty() {
        assertNull(viewModel.shownTax)
    }

    /** Only a stored month can be chosen. It used to pass with months that were never stored, which is how the app could show a payslip that was gone. */
    @Test
    fun testSelectPayslip() =
        runTest {
            val mock1 = createMockPayslip("08/2024")
            val mock2 = createMockPayslip("09/2024")
            fakeDao.insertPayslip(mock1.toEncryptedEntity())
            fakeDao.insertPayslip(mock2.toEncryptedEntity())

            viewModel.selectPayslip(mock2)
            assertEquals(mock2, viewModel.shownMonth)

            viewModel.selectPayslip(mock1)
            assertEquals(mock1, viewModel.shownMonth)

            viewModel.selectPayslip(createMockPayslip("10/2024"))
            assertEquals(mock1, viewModel.shownMonth)
        }

    @Test
    fun testImportPayslipSuccess() =
        runTest {
            fakeDao.insertPayslip(createMockPayslip("07/2024").toEncryptedEntity()) // already selected, so only a finished import can select 08/2024
            val mockPayslip = createMockPayslip("08/2024")
            fakeParser.result = Result.success(mockPayslip)

            viewModel.importPayslip(byteArrayOf(1), "pass", "file.pdf")

            val state = viewModel.uiState.value
            assertEquals(mockPayslip, viewModel.shownMonth)
            assertFalse(state.isLoading)
            assertNull(state.error)
        }

    @Test
    fun testImportPayslipFailure() =
        runTest {
            val exception = Exception("Invalid Password")
            fakeParser.result = Result.failure(exception)

            viewModel.importPayslip(byteArrayOf(1), "pass", "file.pdf")

            val state = viewModel.uiState.value
            assertNull(viewModel.shownMonth)
            assertFalse(state.isLoading)
            assertEquals("Invalid Password", state.importError)
        }

    @Test
    fun testDeletePayslip() =
        runTest {
            val mock1 = createMockPayslip("08/2024")
            val mock2 = createMockPayslip("09/2024")
            fakeDao.insertPayslip(mock1.toEncryptedEntity())
            fakeDao.insertPayslip(mock2.toEncryptedEntity())

            // Re-create ViewModel so that both items are loaded initially and the last one (mock2) is selected
            val testViewModel = testPayslipViewModel(repository, AppSettingsStore(fakeDao))
            assertEquals(mock2, testViewModel.shownMonth)

            // Delete selected
            testViewModel.deletePayslip("09/2024")

            val state = testViewModel.uiState.value
            assertEquals(1, testViewModel.shownList.size)
            assertEquals(mock1, testViewModel.shownMonth)
        }

    @Test
    fun testDeleteNonSelectedPayslip() =
        runTest {
            val mock1 = createMockPayslip("08/2024")
            val mock2 = createMockPayslip("09/2024")
            fakeDao.insertPayslip(mock1.toEncryptedEntity())
            fakeDao.insertPayslip(mock2.toEncryptedEntity())

            val testViewModel = testPayslipViewModel(repository, AppSettingsStore(fakeDao))
            assertEquals(mock2, testViewModel.shownMonth)

            // Delete non-selected mock1
            testViewModel.deletePayslip("08/2024")

            val state = testViewModel.uiState.value
            assertEquals(1, testViewModel.shownList.size)
            assertEquals(mock2, testViewModel.shownMonth) // selected remains mock2
        }

    @Test
    fun testSeedMockData() =
        runTest {
            viewModel.seedMockData()

            val state = viewModel.uiState.value
            // Seeding database populates 48 items
            assertEquals(48, viewModel.shownList.size)
            assertFalse(state.isLoading)
            assertNull(state.error)
        }

    @Test
    fun testClearAllData() =
        runTest {
            fakeDao.insertPayslip(createMockPayslip("08/2024").toEncryptedEntity())
            assertEquals(1, viewModel.shownList.size)

            viewModel.clearAllData()

            val state = viewModel.uiState.value
            assertTrue(viewModel.shownList.isEmpty())
            assertNull(viewModel.shownMonth)
            assertFalse(state.isLoading)
            assertNull(state.error)
        }

    @Test
    fun testGetAvailableYears() =
        runTest {
            val mock1 = createMockPayslip("08/2023")
            val mock2 = createMockPayslip("09/2024")
            val mock3 = createMockPayslip("10/2024")
            fakeDao.insertPayslip(mock1.toEncryptedEntity())
            fakeDao.insertPayslip(mock2.toEncryptedEntity())
            fakeDao.insertPayslip(mock3.toEncryptedEntity())

            val testViewModel = testPayslipViewModel(repository, AppSettingsStore(fakeDao))
            val years = testViewModel.getAvailableYears()

            assertEquals(2, years.size)
            assertEquals(2024, years[0])
            assertEquals(2023, years[1])
        }

    @Test
    fun testGetMonthsForYear() =
        runTest {
            val mock1 = createMockPayslip("08/2023")
            val mock2 = createMockPayslip("09/2024")
            val mock3 = createMockPayslip("10/2024")
            fakeDao.insertPayslip(mock1.toEncryptedEntity())
            fakeDao.insertPayslip(mock2.toEncryptedEntity())
            fakeDao.insertPayslip(mock3.toEncryptedEntity())

            val testViewModel = testPayslipViewModel(repository, AppSettingsStore(fakeDao))
            val months2024 = testViewModel.getMonthsForYear(2024)

            assertEquals(2, months2024.size)
            assertEquals(10, months2024[0].monthNum)
            assertEquals(9, months2024[1].monthNum)

            val months2023 = testViewModel.getMonthsForYear(2023)
            assertEquals(1, months2023.size)
            assertEquals(8, months2023[0].monthNum)
        }

    @Test
    fun testSelectByYearMonth() =
        runTest {
            val mock1 = createMockPayslip("08/2023")
            val mock2 = createMockPayslip("09/2024")
            fakeDao.insertPayslip(mock1.toEncryptedEntity())
            fakeDao.insertPayslip(mock2.toEncryptedEntity())

            val testViewModel = testPayslipViewModel(repository, AppSettingsStore(fakeDao))
            assertEquals(mock2, testViewModel.shownMonth)

            testViewModel.selectByYearMonth(2023, 8)
            assertEquals(mock1, testViewModel.shownMonth)

            testViewModel.selectByYearMonth(2025, 1)
            assertEquals(mock1, testViewModel.shownMonth)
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
                taxAndSavings = TaxAndSavings(1000.0, 900.0, 50.0, 850.0, 100.0, 80.0, 20.0, DsopFund(100.0, 10.0, 0.0, 0.0, 0.0, 110.0)),
            )
        }
}
