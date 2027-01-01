package com.payslipmax.pdfparser.ui

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.crypto.CryptoHelper
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.repository.PayslipStore
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.SyntheticMonths
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** WHY (docs/Plan/17 P7, D6 and the P12 trap): a dark-mode switch builds a new view model. It must keep the chosen month and must not keep the unlock. */
@OptIn(ExperimentalCoroutinesApi::class)
class RecreatedActivityTest {
    private val dao = FakePayslipDao()
    private val repository = PayslipRepository(dao, FakePdfParser(), Dispatchers.Unconfined)
    private lateinit var process: CoroutineScope
    private lateinit var store: PayslipStore
    private val activities = mutableListOf<PayslipViewModel>()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        process = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        store = PayslipStore(repository, process)
    }

    @AfterTest
    fun tearDown() {
        activities.forEach { it.viewModelScope.cancel() }
        process.cancel()
        Dispatchers.resetMain()
    }

    private fun openActivity() = testPayslipViewModel(repository, AppSettingsStore(dao), payslipStore = store).also(activities::add)

    private suspend fun storeTwoMonths() =
        listOf(2023 to 5, 2024 to 8).forEach { (year, month) -> dao.insertPayslip(SyntheticMonths.payslip(year, month, dsopBalance = 1_100_000.0).toEncryptedEntity()) }

    @Test
    fun theChosenMonthAndItsTaxStayWhenTheOldActivityIsGone() =
        runTest {
            storeTwoMonths()
            val old = openActivity()
            old.selectByYearMonth(2023, 5)
            val tax = old.shownTax

            old.viewModelScope.cancel()
            val recreated = openActivity()

            assertEquals("05/2023", recreated.shownMonth?.dateStr)
            assertEquals(tax, recreated.shownTax)
        }

    @Test
    fun theNewActivityStartsLockedAlthoughTheListOutlivesTheOldOne() =
        runTest {
            storeTwoMonths()
            dao.insertSettings(AppSettingsEntity(isLockEnabled = true, appPinHash = CryptoHelper.sha256("1234")))
            val old = openActivity()
            assertTrue(old.verifyPin("1234"))
            assertFalse(old.uiState.value.isAppLocked, "premise: unlocked")

            assertTrue(openActivity().uiState.value.isAppLocked)
        }
}
