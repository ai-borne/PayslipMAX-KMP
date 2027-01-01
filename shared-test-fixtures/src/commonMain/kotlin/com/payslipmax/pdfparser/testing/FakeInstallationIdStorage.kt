package com.payslipmax.pdfparser.testing

import com.payslipmax.pdfparser.telemetry.InstallationIdStorage

/** In-memory [InstallationIdStorage]; defaults to a fresh install (no ID yet). */
class FakeInstallationIdStorage(
    private var storedValue: String? = null,
) : InstallationIdStorage {
    override fun getInstallationId(): String? = storedValue

    override fun saveInstallationId(id: String) {
        storedValue = id
    }
}
