package com.payslipmax.pdfparser.ui

import com.payslipmax.pdfparser.domain.Officer
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.SyntheticLeaveAccumulation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** "Forgot PIN" (docs/Plan/17 P1): only the officer who owns the payslips may remove the PIN, and a refused PDF leaves no trace. */
@OptIn(ExperimentalCoroutinesApi::class)
class PayslipViewModelPinResetTest {
    private lateinit var fakeParser: FakePdfParser
    private lateinit var repository: PayslipRepository
    private lateinit var viewModel: PayslipViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        fakeParser = FakePdfParser()
        repository = PayslipRepository(FakePayslipDao(), fakeParser, Dispatchers.Unconfined)
        viewModel = PayslipViewModel(repository)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun payslip(
        pan: String,
        name: String,
    ): ParsedPayslip = SyntheticLeaveAccumulation.payslip(2026, 4).copy(officer = Officer(name, "ACC", pan))

    private suspend fun store(payslip: ParsedPayslip) {
        fakeParser.result = Result.success(payslip)
        repository.importPayslip(STORED_PDF, "pw", "stored.pdf")
    }

    private fun TestScope.lock(profilePan: String) {
        viewModel.setLockEnabled(true, "1234")
        viewModel.updateProfileOverrides("Officer", "CDA", profilePan)
        runCurrent()
        viewModel.lockApp()
        assertTrue(viewModel.uiState.value.isAppLocked)
    }

    private fun TestScope.resetWith(parse: Result<ParsedPayslip>): Result<Unit> {
        fakeParser.result = parse
        var result: Result<Unit>? = null
        viewModel.resetPinWithPdf(RESET_PDF, "pw", "reset.pdf") { result = it }
        runCurrent()
        return assertNotNull(result)
    }

    private suspend fun assertStored(
        name: String?,
        pdf: ByteArray?,
    ) {
        assertEquals(name, repository.getPayslipByDate(MONTH)?.officer?.name)
        if (pdf == null) assertNull(repository.getPayslipPdf(MONTH)) else assertContentEquals(pdf, repository.getPayslipPdf(MONTH))
    }

    private fun assertUnlocked() {
        val state = viewModel.uiState.value
        assertFalse(state.isAppLocked)
        assertFalse(state.isLockEnabled)
        assertEquals("", state.appPinHash)
        assertFalse(state.isLoading)
    }

    private fun assertStillLocked() {
        val state = viewModel.uiState.value
        assertTrue(state.isAppLocked)
        assertTrue(state.isLockEnabled)
        assertTrue(state.appPinHash.isNotEmpty())
        assertFalse(state.isLoading)
    }

    @Test
    fun ownPdfRemovesThePinAndIsKeptAsAPayslip() =
        runTest {
            lock(profilePan = PAN)

            assertTrue(resetWith(Result.success(payslip(PAN, "Owner"))).isSuccess)

            assertUnlocked()
            assertEquals("", repository.getSettings()?.appPinHash)
            assertStored("Owner", RESET_PDF)
        }

    @Test
    fun unreadablePdfLeavesThePinAndTheStoredPayslipAlone() =
        runTest {
            store(payslip(PAN, "Owner"))
            lock(profilePan = PAN)

            assertTrue(resetWith(Result.failure(Exception("PASSWORD_PROTECTED"))).isFailure)

            assertStillLocked()
            assertStored("Owner", STORED_PDF)
        }

    /** Bug B1 as it is today; the fix turns this round. */
    @Test
    fun todayARefusedPdfStillReplacesTheStoredPayslip() =
        runTest {
            store(payslip(PAN, "Owner"))
            lock(profilePan = PAN)

            assertTrue(resetWith(Result.success(payslip(OTHER_PAN, "Stranger"))).isFailure)

            assertStillLocked()
            assertStored("Stranger", RESET_PDF)
        }

    /** Bug B2 as it is today; the fix turns this round. */
    @Test
    fun todayAnyPdfRemovesThePinWhenNoPanIsTyped() =
        runTest {
            store(payslip(PAN, "Owner"))
            lock(profilePan = "")

            assertTrue(resetWith(Result.success(payslip(OTHER_PAN, "Stranger"))).isSuccess)

            assertUnlocked()
        }

    /** The other half of B2: a PDF whose PAN is blank passes the check too. */
    @Test
    fun todayAPdfWithNoPanRemovesThePin() =
        runTest {
            lock(profilePan = PAN)

            assertTrue(resetWith(Result.success(payslip("", "Stranger"))).isSuccess)

            assertUnlocked()
        }

    /** Bug B9 as it is today; the fix turns this round. */
    @Test
    fun todayAMaskedPanRefusesTheOwner() =
        runTest {
            lock(profilePan = PAN)

            assertTrue(resetWith(Result.success(payslip(MASKED_PAN, "Owner"))).isFailure)

            assertStillLocked()
        }

    private companion object {
        const val MONTH = "04/2026"
        const val PAN = "ABCPE1234F"
        const val MASKED_PAN = "AB*****34F"
        const val OTHER_PAN = "XYZPQ9876K"
        val STORED_PDF = byteArrayOf(1, 2, 3)
        val RESET_PDF = byteArrayOf(7, 8, 9)
    }
}
