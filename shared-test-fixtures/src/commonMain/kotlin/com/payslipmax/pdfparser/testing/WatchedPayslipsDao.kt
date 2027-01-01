package com.payslipmax.pdfparser.testing

import com.payslipmax.pdfparser.database.EncryptedPayslipEntity
import com.payslipmax.pdfparser.database.PayslipDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

/**
 * [dao] whose payslip stream can be watched and held back (docs/Plan/17 P7): each reader of it decrypts every payslip, so tests count them, and
 * [FakePayslipDao] answers at once, which hides what the app does while it waits.
 */
class WatchedPayslipsDao(
    private val dao: FakePayslipDao = FakePayslipDao(),
) : PayslipDao by dao {
    private val answers = MutableStateFlow(true)
    private var nextFailure: Exception? = null

    /** How many are reading the payslips now. */
    var readers = 0
        private set

    /** The database stops answering new readers until [answer]. */
    fun holdBack() {
        answers.value = false
    }

    /** The next reading fails with [failure], and the ones after it wait for [answer], so a test can look at the app in between. */
    fun failOnceWith(failure: Exception) {
        nextFailure = failure
        holdBack()
    }

    fun answer() {
        answers.value = true
    }

    override fun getAllPayslips(): Flow<List<EncryptedPayslipEntity>> =
        flow {
            readers++
            try {
                nextFailure?.let {
                    nextFailure = null
                    throw it
                }
                answers.first { it }
                emitAll(dao.getAllPayslips())
            } finally {
                readers--
            }
        }
}
