package com.payslipmax.pdfparser.ui

import com.payslipmax.pdfparser.domain.LEGACY_UNREAD_PAN
import com.payslipmax.pdfparser.domain.Officer
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.SyntheticLeaveAccumulation
import com.payslipmax.pdfparser.ui.settings.PreferencesViewModel
import com.payslipmax.pdfparser.ui.settings.testPreferences
import com.payslipmax.pdfparser.ui.theme.AppStrings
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
    private val dao = FakePayslipDao()
    private lateinit var fakeParser: FakePdfParser
    private lateinit var repository: PayslipRepository
    private lateinit var viewModel: PayslipViewModel
    private lateinit var preferences: PreferencesViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        fakeParser = FakePdfParser()
        repository = PayslipRepository(dao, fakeParser, Dispatchers.Unconfined)
        viewModel = testPayslipViewModel(repository, AppSettingsStore(dao))
        preferences = testPreferences(dao)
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
        preferences.updateProfileOverrides("Officer", "CDA", profilePan)
        runCurrent()
        viewModel.lockApp()
        assertTrue(viewModel.uiState.value.isAppLocked)
    }

    private fun TestScope.resetWith(parse: Result<ParsedPayslip>): Result<Unit> {
        fakeParser.result = parse
        var result: Result<Unit>? = null
        viewModel.resetPinWithPdf(RESET_PDF, "pw") { result = it }
        runCurrent()
        return assertNotNull(result)
    }

    /** The dialog shows this text as it is, so each refusal must say what the officer can do about it. */
    private fun assertRefused(
        message: String,
        result: Result<Unit>,
    ) = assertEquals(message, result.exceptionOrNull()?.message)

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
            assertEquals("", dao.getSettings()?.appPinHash)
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

    /** B1: the check comes before the save, so a stranger's payslip never replaces the owner's. */
    @Test
    fun aRefusedPdfWritesNothing() =
        runTest {
            store(payslip(PAN, "Owner"))
            lock(profilePan = PAN)

            assertRefused(AppStrings.lockScreenResetErrorMismatch, resetWith(Result.success(payslip(OTHER_PAN, "Stranger"))))

            assertStillLocked()
            assertStored("Owner", STORED_PDF)
        }

    /** D1: a usable PAN typed in Settings is the only one that counts, even when the stored payslips would match the PDF. */
    @Test
    fun aTypedPanIsTheOnlyOneThatCounts() =
        runTest {
            store(payslip(OTHER_PAN, "Stored"))
            lock(profilePan = PAN)

            assertRefused(AppStrings.lockScreenResetErrorMismatch, resetWith(Result.success(payslip(OTHER_PAN, "Stranger"))))

            assertStillLocked()
            assertStored("Stored", STORED_PDF)
        }

    /** B2: with no PAN typed in Settings, the stored payslips say who the owner is. */
    @Test
    fun withNoTypedPanAStrangersPdfIsRefused() =
        runTest {
            store(payslip(MASKED_PAN, "Owner"))
            lock(profilePan = "")

            assertRefused(AppStrings.lockScreenResetErrorMismatch, resetWith(Result.success(payslip(OTHER_PAN, "Stranger"))))

            assertStillLocked()
            assertStored("Owner", STORED_PDF)
        }

    @Test
    fun withNoTypedPanTheOwnersPdfStillResets() =
        runTest {
            store(payslip(MASKED_PAN, "Owner"))
            lock(profilePan = "")

            assertTrue(resetWith(Result.success(payslip(MASKED_PAN, "Owner"))).isSuccess)

            assertUnlocked()
        }

    /** D1: nothing to compare with is a refusal, not a pass. */
    @Test
    fun withNoPanAnywhereEveryPdfIsRefused() =
        runTest {
            lock(profilePan = "")

            assertRefused(AppStrings.lockScreenResetErrorNoKnownPan, resetWith(Result.success(payslip(PAN, "Stranger"))))

            assertStillLocked()
            assertStored(null, null)
        }

    /** B2, second half. The parser leaves a PAN it could not read blank. */
    @Test
    fun aPdfWithNoReadablePanIsRefused() =
        runTest {
            lock(profilePan = PAN)

            assertRefused(AppStrings.lockScreenResetErrorPdfPanUnread, resetWith(Result.success(payslip(pan = "", "Stranger"))))

            assertStillLocked()
            assertStored(null, null)
        }

    /** P1b: the old stand-in is one officer's real masked PAN. Printed on a PDF read just now, it is theirs, and the PAN they typed proves it. */
    @Test
    fun theOfficerWhosePanLooksLikeTheOldStandInCanReset() =
        runTest {
            store(payslip(LEGACY_UNREAD_PAN, "Owner"))
            lock(profilePan = LEGACY_UNREAD_PAN.replace("*****", "CPE12"))

            assertTrue(resetWith(Result.success(payslip(LEGACY_UNREAD_PAN, "Owner"))).isSuccess)

            assertUnlocked()
        }

    /** P1b: in a stored payslip the same value may only mean "not read", so it must not let that officer's PDF open a stranger's phone. */
    @Test
    fun aStoredOldStandInProvesNothing() =
        runTest {
            store(payslip(LEGACY_UNREAD_PAN, "Owner"))
            lock(profilePan = "")

            assertRefused(AppStrings.lockScreenResetErrorNoKnownPan, resetWith(Result.success(payslip(LEGACY_UNREAD_PAN, "Stranger"))))

            assertStillLocked()
            assertStored("Owner", STORED_PDF)
        }

    /** B9: payslips print a masked PAN, Settings holds the full one. */
    @Test
    fun aMaskedPanMatchesTheFullOne() =
        runTest {
            lock(profilePan = PAN)

            assertTrue(resetWith(Result.success(payslip(MASKED_PAN, "Owner"))).isSuccess)

            assertUnlocked()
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
