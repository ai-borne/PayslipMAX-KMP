package com.payslipmax.pdfparser.testing

import com.payslipmax.pdfparser.database.PayslipCorrectionEntity
import com.payslipmax.pdfparser.database.PayslipDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach

/**
 * [dao] whose corrections can be held back, broken and counted (docs/Plan/17 P8). [FakePayslipDao] answers at once and never fails, which hides
 * what happens when the officer leaves, or taps again, while the database is busy.
 */
class WatchedCorrectionsDao(
    private val dao: PayslipDao = FakePayslipDao(),
) : PayslipDao by dao {
    private val isReading = MutableStateFlow(true)
    private val isWriting = MutableStateFlow(true)
    private val isTelling = MutableStateFlow(true)

    /** When set, reading or writing a month's corrections fails with it. */
    var readingFailsWith: Exception? = null
    var writingFailsWith: Exception? = null

    /** How often a month's corrections were stored. */
    var writes = 0
        private set

    fun holdReading() {
        isReading.value = false
    }

    fun holdWriting() {
        isWriting.value = false
    }

    fun answerWriting() {
        isWriting.value = true
    }

    /** Stored corrections reach the payslip list only after [answer], as on a phone that decrypts many payslips. */
    fun holdList() {
        isTelling.value = false
    }

    fun answer() {
        isTelling.value = true
        isReading.value = true
        isWriting.value = true
    }

    override fun getAllCorrections(): Flow<List<PayslipCorrectionEntity>> = dao.getAllCorrections().onEach { isTelling.first { it } }

    override suspend fun getCorrectionByDate(dateStr: String): PayslipCorrectionEntity? {
        isReading.first { it }
        readingFailsWith?.let { throw it }
        return dao.getCorrectionByDate(dateStr)
    }

    override suspend fun insertCorrection(correction: PayslipCorrectionEntity) {
        isWriting.first { it }
        writingFailsWith?.let { throw it }
        writes++
        dao.insertCorrection(correction)
    }
}
