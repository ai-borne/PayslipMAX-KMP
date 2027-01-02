package com.payslipmax.pdfparser.di

import com.payslipmax.pdfparser.billing.BillingManager
import com.payslipmax.pdfparser.billing.BillingSource
import com.payslipmax.pdfparser.billing.provideBillingManager
import com.payslipmax.pdfparser.ui.support.EmailSender
import com.payslipmax.pdfparser.ui.support.IssueReporter
import com.payslipmax.pdfparser.utils.shareTextViaEmail
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * The one billing manager that Premium and the support report both use. A `factory`, not a `single`: `provideBillingManager()` already
 * keeps the real manager for the whole process, and answers with a stand-in only while it cannot build the real one. A `single` would keep
 * the stand-in until the app restarts; a `factory` asks again, so the real one is used as soon as it exists. Whoever lives as long as the
 * app takes the [BillingSource], which asks this `factory` each time.
 */
fun billingModule(): Module =
    module {
        factory<BillingManager> { provideBillingManager() }
        factory<BillingSource> { BillingSource { get<BillingManager>() } }
    }

/** Settings > Report an Issue. A `factory`: it has no state to share, only Settings uses it, and it must not hold on to an early stand-in either. */
fun supportModule(): Module =
    module {
        factory<EmailSender> { EmailSender(::shareTextViaEmail) }
        factory { IssueReporter(installationIds = get(), billingManager = get(), emailSender = get()) }
    }
