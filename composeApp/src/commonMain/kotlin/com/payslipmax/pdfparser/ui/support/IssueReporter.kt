package com.payslipmax.pdfparser.ui.support

import com.payslipmax.pdfparser.billing.BillingManager
import com.payslipmax.pdfparser.platform.PlatformSystemInfo
import com.payslipmax.pdfparser.platform.getPlatformSystemInfo
import com.payslipmax.pdfparser.platform.platformAppVersion
import com.payslipmax.pdfparser.telemetry.DiagnosticReportGenerator
import com.payslipmax.pdfparser.telemetry.InstallationIdManager
import com.payslipmax.pdfparser.telemetry.TelemetrySanitizer
import com.payslipmax.pdfparser.ui.theme.AppStringsSupport

/** Opens the phone's mail app with a ready-made email. Its own type, not a bare function, so the Koin graph test sees when it is not bound. */
fun interface EmailSender {
    fun send(
        to: String,
        subject: String,
        body: String,
    )
}

/** Device/app facts embedded in a support report; injectable so tests need no platform APIs. */
data class IssueReportEnvironment(
    val appVersion: String,
    val installationId: String,
    val systemInfo: PlatformSystemInfo,
)

/**
 * Settings > Report an Issue: builds the support report and hands it to the mail app. Holds no state. Every value in the report is read
 * when the user presses Send, never when this is built: RevenueCat can learn the purchase ID after Settings was opened.
 */
class IssueReporter(
    private val installationIds: InstallationIdManager,
    internal val billingManager: BillingManager,
    private val emailSender: EmailSender,
) {
    private fun currentEnvironment() =
        IssueReportEnvironment(
            appVersion = platformAppVersion(),
            installationId = installationIds.getOrCreateInstallationId(),
            systemInfo = getPlatformSystemInfo(),
        )

    /**
     * Builds the diagnostic report, appending the user's PII-sanitized description. The purchase ID is RevenueCat's anonymous ID (never a
     * custom one, see `anonymousAppUserIdOrNull`), so support can find the user's subscription; without one the report has no such line.
     */
    internal fun buildDiagnosticReport(
        userDescription: String,
        environment: IssueReportEnvironment,
    ): String {
        val report =
            DiagnosticReportGenerator.generateReport(
                appVersion = environment.appVersion,
                installationId = environment.installationId,
                osVersion = environment.systemInfo.osVersion,
                deviceModel = environment.systemInfo.deviceModel,
                cpuArch = environment.systemInfo.cpuArchitecture,
                lastScreen = AppStringsSupport.reportIssueScreenName,
                lastOperation = AppStringsSupport.reportIssueOperationName,
                purchaseId = billingManager.anonymousAppUserId(),
            )
        val description = TelemetrySanitizer.sanitizeFreeText(userDescription).trim()
        if (description.isEmpty()) return report
        return report + AppStringsSupport.reportIssueUserDescriptionHeader + "\n" + description + "\n"
    }

    /** Sends the report to support; version + installation ID in the subject let triagers filter. */
    fun submitIssueReport(
        userDescription: String,
        environment: IssueReportEnvironment = currentEnvironment(),
    ) {
        val subject =
            "${AppStringsSupport.reportIssueEmailSubject} " +
                "(v${environment.appVersion}, ${environment.installationId})"
        emailSender.send(AppStringsSupport.supportEmail, subject, buildDiagnosticReport(userDescription, environment))
    }
}
