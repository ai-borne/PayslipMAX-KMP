package com.payslipmax.pdfparser

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.OpenedPdfCopies
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.SyntheticMonths
import com.payslipmax.pdfparser.ui.PayslipViewModel
import com.payslipmax.pdfparser.ui.corrections.CorrectionSessionViewModel
import com.payslipmax.pdfparser.ui.corrections.testCorrections
import com.payslipmax.pdfparser.ui.settings.testPreferences
import com.payslipmax.pdfparser.ui.testPayslipViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * WHY (docs/Plan/17 P8): on the iPhone a swipe from the edge leaves the payslip page without asking it, so it would throw half-made corrections
 * away. Swift asks [IosNavHost.hasActiveUnsavedSubState] before it lets the swipe begin.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EditingSwipeGuardIosTest {
    private lateinit var viewModel: PayslipViewModel
    private lateinit var corrections: CorrectionSessionViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val dao = FakePayslipDao()
        runBlocking { dao.insertPayslip(SyntheticMonths.payslip(2024, 8, dsopBalance = 2_200_000.0).toEncryptedEntity()) }
        viewModel = testPayslipViewModel(PayslipRepository(dao, FakePdfParser(), Dispatchers.Unconfined), AppSettingsStore(dao))
        corrections = viewModel.testCorrections()
        startKoin {
            modules(
                module {
                    single { testPreferences(dao) }
                    single { viewModel }
                    single { corrections }
                    single { OpenedPdfCopies() }
                },
            )
        }
    }

    @AfterTest
    fun tearDown() {
        viewModel.viewModelScope.cancel()
        stopKoin()
        Dispatchers.resetMain()
    }

    @Test
    fun theSwipeIsHeldBackOnlyWhileEditing() {
        val host = IosNavHost(onPickPdf = {}, showPdf = { _, _ -> }, onPickBackup = {}, pushScreen = {}, requestPop = {})
        assertFalse(host.hasActiveUnsavedSubState())

        corrections.start("08/2024")
        assertTrue(host.hasActiveUnsavedSubState())

        corrections.cancel()
        assertFalse(host.hasActiveUnsavedSubState())
    }
}
