package com.payslipmax.pdfparser

import com.payslipmax.pdfparser.repository.StoredPayslips
import com.payslipmax.pdfparser.ui.PayslipUiState
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** WHY (docs/Plan/17 P7): the splash hides the two things the first screen must not guess: whether the app is locked and which payslips there are. */
class MainActivitySplashConditionTest {
    private val lockRead = PayslipUiState(isLockSettingRead = true)
    private val loaded = StoredPayslips(isLoaded = true)

    @Test
    fun `keeps splash on screen while the initial payslip load is in flight`() {
        assertTrue(keepSplashOnScreen(lockRead, StoredPayslips()))
    }

    @Test
    fun `keeps splash on screen until the lock setting has been read`() {
        assertTrue(keepSplashOnScreen(PayslipUiState(), loaded))
    }

    @Test
    fun `releases splash once the initial payslip load has completed`() {
        assertFalse(keepSplashOnScreen(lockRead, loaded))
    }

    @Test
    fun `releases splash when the payslips cannot be read so the dashboard can say so`() {
        assertFalse(keepSplashOnScreen(lockRead, StoredPayslips(hasReadFailed = true)))
    }

    @Test
    fun `never brings the splash back for a job that runs later`() {
        assertFalse(keepSplashOnScreen(lockRead.copy(isLoading = true), loaded))
    }
}
