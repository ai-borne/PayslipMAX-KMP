package com.payslipmax.pdfparser.repository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update

/**
 * Lets a wipe run only when no job is writing payslip data (docs/Plan/17 P10). Without it an import or a re-parse that was already running wrote
 * the payslips back after the officer had deleted them. Jobs never wait for each other: what two jobs may do together is their own affair.
 */
class StoredDataGate {
    private data class Inside(
        val jobs: Int = 0,
        val isWiping: Boolean = false,
    )

    private val inside = MutableStateFlow(Inside())

    /** Runs [work], which writes payslips or what is made from them, once no wipe is running. A job may hold another job. */
    suspend fun <T> job(work: suspend () -> T): T {
        enter()
        try {
            return work()
        } finally {
            inside.update { it.copy(jobs = it.jobs - 1) }
        }
    }

    private suspend fun enter() {
        while (true) {
            val now = inside.first { !it.isWiping }
            if (inside.compareAndSet(now, now.copy(jobs = now.jobs + 1))) return
        }
    }

    /** Runs [work] with every job kept out, or returns null without running it when a job or another wipe is running. */
    internal suspend fun <T : Any> alone(work: suspend () -> T): T? {
        if (!inside.compareAndSet(Inside(), Inside(isWiping = true))) return null
        try {
            return work()
        } finally {
            inside.value = Inside()
        }
    }
}
