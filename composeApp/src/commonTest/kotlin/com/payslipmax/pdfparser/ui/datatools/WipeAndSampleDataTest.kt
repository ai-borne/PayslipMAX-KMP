package com.payslipmax.pdfparser.ui.datatools

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.repository.WipeResult
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.SlowSettingsDao
import com.payslipmax.pdfparser.testing.SyntheticMonths
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The two jobs that start by deleting everything: the officer's wipe and a test build's made-up payslips (docs/Plan/17 P10). */
@OptIn(ExperimentalCoroutinesApi::class)
class WipeAndSampleDataTest {
    private val main = UnconfinedTestDispatcher()
    private val dao = FakePayslipDao()
    private val slow = SlowSettingsDao(dao)
    private val tools = TestDataTools(PayslipRepository(slow, FakePdfParser(), Dispatchers.Unconfined), AppSettingsStore(slow), main)
    private val wipe = tools.wipe
    private val sampleData = tools.sampleData
    private val withPin = AppSettingsEntity(isLockEnabled = true, appPinHash = "made-up-hash", profileName = "Test Officer")

    @BeforeTest
    fun setUp() = Dispatchers.setMain(main)

    @AfterTest
    fun tearDown() {
        listOf(wipe, sampleData).forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
    }

    private suspend fun months() = dao.getAllPayslips().first().map { it.dateStr }

    private suspend fun fillThePhone() {
        dao.insertSettings(withPin)
        dao.insertPayslip(SyntheticMonths.payslip(2024, 8, dsopBalance = 1_100_000.0).toEncryptedEntity())
    }

    @Test
    fun aWipeRunsOnceAndItsResultWaitsUntilItIsPutAway() =
        runTest {
            fillThePhone()
            assertEquals(WipeUiState.Idle, wipe.state.value)

            wipe.wipe()
            wipe.wipe()
            runCurrent()
            assertEquals(WipeUiState.Running, wipe.state.value)
            wipe.dismiss()
            assertEquals(WipeUiState.Running, wipe.state.value, "a running wipe cannot be put away")
            advanceUntilIdle()

            assertEquals(WipeUiState.Ended(WipeResult.DONE), wipe.state.value)
            assertEquals(1, tools.wiper.wipes.value, "the second press did nothing")
            wipe.dismiss()
            assertEquals(WipeUiState.Idle, wipe.state.value)
        }

    /** WHY: a tester with a PIN set fills the app with made-up payslips and must not lose the lock on the way. */
    @Test
    fun samplePayslipsReplaceWhatIsStoredAndKeepEverySetting() =
        runTest {
            fillThePhone()

            sampleData.fill()
            advanceUntilIdle()

            assertEquals(48, months().size)
            assertEquals(withPin, dao.getSettings())
            assertFalse(sampleData.hasFailed.value)
        }

    @Test
    fun samplePayslipsThatFailSaySoUntilTheNextTryWorks() =
        runTest {
            dao.failClearAllWith = IllegalStateException("/data/made/up ABCDE1234F")
            sampleData.fill()
            advanceUntilIdle()
            assertTrue(sampleData.hasFailed.value)

            dao.failClearAllWith = null
            sampleData.fill()
            advanceUntilIdle()
            assertFalse(sampleData.hasFailed.value)
        }

    @Test
    fun samplePayslipsWaitForAWipe() =
        runTest {
            val end = CompletableDeferred<Unit>()
            fillThePhone()
            val other = launch { tools.gate.job { end.await() } }
            runCurrent()
            wipe.wipe()
            advanceUntilIdle()
            assertEquals(WipeUiState.Ended(WipeResult.BUSY), wipe.state.value, "premise: a job keeps a wipe out")
            end.complete(Unit)
            other.join()

            wipe.wipe()
            runCurrent()
            assertEquals(emptyList(), months(), "premise: the payslips are gone and the wipe still clears the PIN")
            sampleData.fill()
            runCurrent()
            assertEquals(emptyList(), months())
            advanceUntilIdle()

            assertEquals(48, months().size)
        }
}
