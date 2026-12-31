package com.payslipmax.pdfparser.ui

import com.payslipmax.pdfparser.database.*
import com.payslipmax.pdfparser.domain.*
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.ui.theme.AppStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PayslipViewModelSettingsTest {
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
        viewModel = PayslipViewModel(repository)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testSettingsChanges() =
        runTest {
            viewModel.setPremiumEnabled(true)
            viewModel.setAppTheme("dark")
            viewModel.updateProfileOverrides("Test Officer", "CDA123", "PAN123")
            runCurrent()

            val state = viewModel.uiState.value
            assertTrue(state.isPremiumEnabled)
            assertEquals("dark", state.appTheme)
            assertEquals("Test Officer", state.profileName)
            assertEquals("CDA123", state.profileCdaNumber)
            assertEquals("PAN123", state.profilePanNumber)
        }

    @Test
    fun testPasscodeLock() =
        runTest {
            viewModel.setLockEnabled(true, "1234")
            runCurrent()

            val state = viewModel.uiState.value
            assertTrue(state.isLockEnabled)
            assertFalse(state.isAppLocked)

            val coldViewModel = PayslipViewModel(repository)
            runCurrent()
            assertTrue(coldViewModel.uiState.value.isLockEnabled)
            assertTrue(coldViewModel.uiState.value.isAppLocked)

            assertFalse(coldViewModel.verifyPin("0000"))
            assertTrue(coldViewModel.uiState.value.isAppLocked)

            assertTrue(coldViewModel.verifyPin("1234"))
            assertFalse(coldViewModel.uiState.value.isAppLocked)

            coldViewModel.lockApp()
            assertTrue(coldViewModel.uiState.value.isAppLocked)

            assertTrue(coldViewModel.verifyPin("1234"))
            assertFalse(coldViewModel.uiState.value.isAppLocked)
        }

    /** WHY: the column is in the backup format, so a choice stored by an older version must not be lost when another setting changes. */
    @Test
    fun aStoredLocalAiChoiceSurvivesEveryOtherSettingsChange() =
        runTest {
            repository.saveSettings(AppSettingsEntity(useLocalAi = true))

            viewModel.setAppTheme("dark")
            viewModel.setTelemetryEnabled(false)
            viewModel.setPremiumEnabled(true)
            viewModel.setLockEnabled(true, "1234")
            viewModel.updateProfileOverrides("Test Officer", "CDA123", "PAN123")
            runCurrent()

            val stored = assertNotNull(repository.getSettings())
            assertEquals("dark", stored.appTheme)
            assertTrue(stored.useLocalAi)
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

    @Test
    fun testResetPinWithPdfSuccess() =
        runTest {
            viewModel.setLockEnabled(true, "1234")
            viewModel.updateProfileOverrides("Test Officer", "CDA123", "ABCPE1234F")
            runCurrent()
            viewModel.lockApp()
            runCurrent()
            assertTrue(viewModel.uiState.value.isAppLocked)

            val mockPayslip =
                createMockPayslip("04/2026").let {
                    it.copy(officer = it.officer.copy(pan = "ABCPE1234F"))
                }
            fakeParser.result = Result.success(mockPayslip)

            var callbackResult: Result<Unit>? = null
            viewModel.resetPinWithPdf(
                pdfBytes = byteArrayOf(1, 2, 3),
                password = "pass",
            ) { callbackResult = it }
            runCurrent()

            val result = callbackResult
            assertNotNull(result)
            assertTrue(result.isSuccess)
            val state = viewModel.uiState.value
            assertFalse(state.isLockEnabled)
            assertFalse(state.isAppLocked)
            assertEquals("", state.appPinHash)
        }

    @Test
    fun testResetPinWithPdfPanMismatch() =
        runTest {
            viewModel.setLockEnabled(true, "1234")
            viewModel.updateProfileOverrides("Test Officer", "CDA123", "ABCPE1234F")
            runCurrent()
            viewModel.lockApp()
            runCurrent()
            assertTrue(viewModel.uiState.value.isAppLocked)

            val mockPayslip =
                createMockPayslip("04/2026").let {
                    it.copy(officer = it.officer.copy(pan = "XYZPQ9876K"))
                }
            fakeParser.result = Result.success(mockPayslip)

            var callbackResult: Result<Unit>? = null
            viewModel.resetPinWithPdf(
                pdfBytes = byteArrayOf(1, 2, 3),
                password = "pass",
            ) { callbackResult = it }
            runCurrent()

            val result = callbackResult
            assertNotNull(result)
            assertTrue(result.isFailure)
            assertEquals(AppStrings.lockScreenResetErrorMismatch, result.exceptionOrNull()?.message)
            assertTrue(viewModel.uiState.value.isAppLocked)
        }

    @Test
    fun testProfileOverridesSanitizationIntegration() =
        runTest {
            viewModel.updateProfileOverrides("  Col K. Singh  ", " cda999 ", " pan1234x ")
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals("Col K. Singh", state.profileName)
            assertEquals("CDA999", state.profileCdaNumber)
            assertEquals("PAN1234X", state.profilePanNumber)

            val persisted = repository.getSettings()
            assertNotNull(persisted)
            assertEquals("Col K. Singh", persisted.profileName)
            assertEquals("CDA999", persisted.profileCdaNumber)
            assertEquals("PAN1234X", persisted.profilePanNumber)
        }

    @Test
    fun testResetPinWithPdfUsingSanitizedPan() =
        runTest {
            viewModel.setLockEnabled(true, "1234")
            viewModel.updateProfileOverrides("  Col K. Singh  ", " cda999 ", " abcpe1234f ")
            runCurrent()
            viewModel.lockApp()
            runCurrent()
            assertTrue(viewModel.uiState.value.isAppLocked)

            val mockPayslip =
                createMockPayslip("04/2026").let {
                    it.copy(officer = it.officer.copy(pan = "ABCPE1234F"))
                }
            fakeParser.result = Result.success(mockPayslip)

            var callbackResult: Result<Unit>? = null
            viewModel.resetPinWithPdf(
                pdfBytes = byteArrayOf(1, 2, 3),
                password = "pass",
            ) { callbackResult = it }
            runCurrent()

            val result = callbackResult
            assertNotNull(result)
            assertTrue(result.isSuccess)
            val state = viewModel.uiState.value
            assertFalse(state.isLockEnabled)
            assertFalse(state.isAppLocked)
            assertEquals("", state.appPinHash)
        }

    @Test
    fun testResetPinWithPdfUntrimmedParsedPanMatchesSanitizedPan() =
        runTest {
            viewModel.setLockEnabled(true, "1234")
            viewModel.updateProfileOverrides("Col K. Singh", "CDA999", "ABCPE1234F")
            runCurrent()
            viewModel.lockApp()
            runCurrent()
            assertTrue(viewModel.uiState.value.isAppLocked)

            val mockPayslip =
                createMockPayslip("04/2026").let {
                    it.copy(officer = it.officer.copy(pan = "  abcpe1234f  "))
                }
            fakeParser.result = Result.success(mockPayslip)

            var callbackResult: Result<Unit>? = null
            viewModel.resetPinWithPdf(
                pdfBytes = byteArrayOf(1, 2, 3),
                password = "pass",
            ) { callbackResult = it }
            runCurrent()

            val result = callbackResult
            assertNotNull(result)
            assertTrue(result.isSuccess)
            assertFalse(viewModel.uiState.value.isAppLocked)
        }
}
