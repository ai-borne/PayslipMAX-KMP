package com.payslipmax.pdfparser.ui.settings

import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.telemetry.GemmaInstallTelemetry
import com.payslipmax.pdfparser.testing.FakeGemmaInstallTelemetry
import com.payslipmax.pdfparser.testing.FakePayslipDao

/** The app's one preferences model over a fake database. Pass the test's own [dao], so that it and the other view models share one row. */
fun testPreferences(
    dao: PayslipDao = FakePayslipDao(),
    telemetry: GemmaInstallTelemetry = FakeGemmaInstallTelemetry(),
) = PreferencesViewModel(AppSettingsStore(dao), telemetry)
