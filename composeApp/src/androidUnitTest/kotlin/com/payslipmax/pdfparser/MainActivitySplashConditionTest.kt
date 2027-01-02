package com.payslipmax.pdfparser

import com.payslipmax.pdfparser.repository.StoredPayslips
import com.payslipmax.pdfparser.ui.PayslipUiState
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** WHY (docs/Plan/17 P7): the splash hides what the first screen must not guess: whether the app is locked, who has Premium and which payslips there are. */
class MainActivitySplashConditionTest {
    private val lockRead = PayslipUiState(isLockSettingRead = true)
    private val loaded = StoredPayslips(isLoaded = true)

    @Test
    fun `keeps splash on screen while the initial payslip load is in flight`() {
        assertTrue(keepSplashOnScreen(lockRead, StoredPayslips(), isPremiumRead = true))
    }

    @Test
    fun `keeps splash on screen until the lock setting has been read`() {
        assertTrue(keepSplashOnScreen(PayslipUiState(), loaded, isPremiumRead = true))
    }

    /** An officer who paid must not see locks flash while the phone's own answer is being read (docs/Plan/17 P11). */
    @Test
    fun `keeps splash on screen until it is known who has Premium`() {
        assertTrue(keepSplashOnScreen(lockRead, loaded, isPremiumRead = false))
    }

    @Test
    fun `releases splash once the initial payslip load has completed`() {
        assertFalse(keepSplashOnScreen(lockRead, loaded, isPremiumRead = true))
    }

    @Test
    fun `releases splash when the payslips cannot be read so the dashboard can say so`() {
        assertFalse(keepSplashOnScreen(lockRead, StoredPayslips(hasReadFailed = true), isPremiumRead = true))
    }

    @Test
    fun `never brings the splash back for a job that runs later`() {
        assertFalse(keepSplashOnScreen(lockRead.copy(isLoading = true), loaded, isPremiumRead = true))
    }
}
