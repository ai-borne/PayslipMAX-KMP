package com.payslipmax.pdfparser.ui.corrections

import com.payslipmax.pdfparser.telemetry.CrashReporter
import com.payslipmax.pdfparser.testing.FakeCrashReporter
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** WHY (docs/Plan/17 P8, 14a P10): a `Logger` line also goes to Crashlytics, and a storage message can quote the row: the officer's pay figures. */
class CorrectionLogLeakTest : CorrectionHarness() {
    private val reporter = FakeCrashReporter()
    private val leaky = IllegalStateException("/data/made/up/payslips.db 08/2024 BPAY 160000.0")

    @BeforeTest
    fun listen() {
        stopKoin()
        startKoin { modules(module { single<CrashReporter> { reporter } }) }
    }

    @AfterTest
    fun stopListening() = stopKoin()

    @Test
    fun aFailureIsLoggedWithItsTypeOnly() {
        dao.readingFailsWith = leaky
        corrections.start(AUGUST)
        dao.readingFailsWith = null
        dao.writingFailsWith = leaky
        corrections.fixOneField(AUGUST, BASIC_PAY)

        val lines = listOf("Reading the corrections failed: IllegalStateException", "Saving the corrections failed: IllegalStateException")
        assertEquals(lines.map { "ERROR [CorrectionSession] $it" }, reporter.logs)
        assertTrue(reporter.exceptions.isEmpty())
    }

    @Test
    fun correctingLogsNothing() {
        corrections.start(AUGUST)
        corrections.edit(BASIC_PAY)
        corrections.save()
        corrections.fixOneField(AUGUST, tax(11.0))

        assertEquals(2, dao.writes, "premise: both were stored")
        assertEquals(emptyList(), reporter.logs)
    }
}
