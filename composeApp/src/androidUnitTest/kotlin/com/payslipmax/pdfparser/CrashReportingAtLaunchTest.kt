package com.payslipmax.pdfparser

import com.google.firebase.crashlytics.FirebaseCrashlytics
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

/**
 * WHY (docs/Plan/17 P5): Crashlytics remembers the officer's opt-out between launches. Launching used to switch it back on, which also sends
 * the reports that were waiting, until the stored settings had been read and switched it off again.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CrashReportingAtLaunchTest {
    private val crashlytics = mockk<FirebaseCrashlytics>(relaxed = true)
    private val originalHandler = Thread.getDefaultUncaughtExceptionHandler()

    @BeforeTest
    fun setUp() {
        mockkStatic(FirebaseCrashlytics::class)
        every { FirebaseCrashlytics.getInstance() } returns crashlytics
        // The app's handler passes a crash on to the one before it; here that one must not end the test run.
        Thread.setDefaultUncaughtExceptionHandler { _, _ -> }
        (RuntimeEnvironment.getApplication() as PayslipApplication).onCreate()
    }

    @AfterTest
    fun tearDown() {
        Thread.setDefaultUncaughtExceptionHandler(originalHandler)
        unmockkStatic(FirebaseCrashlytics::class)
        org.koin.core.context.stopKoin()
    }

    @Test
    fun launchingLeavesTheRememberedChoiceAlone() {
        verify(exactly = 0) { crashlytics.setCrashlyticsCollectionEnabled(any<Boolean>()) }
    }

    @Test
    fun aCrashIsStillHandedToCrashlytics() {
        val crash = IllegalStateException("made up")

        Thread.getDefaultUncaughtExceptionHandler()?.uncaughtException(Thread.currentThread(), crash)

        verify(exactly = 1) { crashlytics.recordException(crash) }
    }
}
