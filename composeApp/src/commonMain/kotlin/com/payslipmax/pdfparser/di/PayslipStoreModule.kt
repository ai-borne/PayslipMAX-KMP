package com.payslipmax.pdfparser.di

import com.payslipmax.pdfparser.repository.AuditHistoryUpdater
import com.payslipmax.pdfparser.repository.PayslipStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.koin.core.qualifier.named
import org.koin.dsl.module
import org.koin.dsl.onClose

/** The scope the two below work in: as long as the app, longer than any screen or view model. */
internal val payslipStoreScope = named("payslipStoreScope")

/**
 * One store and one updater per process (docs/Plan/17 P7): every screen, also each iPhone screen with its own tree and a recreated activity,
 * must show the same month, and each further store would decrypt every payslip again. A function, so each test graph gets its own.
 */
internal fun payslipStoreModule() =
    module {
        single(payslipStoreScope) { CoroutineScope(SupervisorJob() + Dispatchers.Default) } onClose { it?.cancel() }
        single { PayslipStore(repository = get(), scope = get(payslipStoreScope)) }
        single { AuditHistoryUpdater(store = get(), repository = get(), intelligence = get(), gate = get(), scope = get(payslipStoreScope)) }
    }
