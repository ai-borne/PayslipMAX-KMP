package com.payslipmax.pdfparser.repository

import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

/**
 * What every screen shows. [selectedMonth] is a month's id ("08/2024"), never a copy of the payslip, so [selected] always has today's figures.
 * An empty list means "no payslips" only when [isLoaded].
 */
data class StoredPayslips(
    val payslips: List<ParsedPayslip> = emptyList(),
    val selectedMonth: String? = null,
    /** An imported month the list does not hold yet; it is chosen once it does. */
    val awaitedMonth: String? = null,
    val isLoaded: Boolean = false,
    val hasReadFailed: Boolean = false,
) {
    val selected: ParsedPayslip? = payslips.find { it.dateStr == selectedMonth }
}

/**
 * The one owner of which payslips are stored and which month is chosen (docs/Plan/17 P7). It is the app's only lasting reader of them, because
 * each reader decrypts every payslip again on every change (bug B3). It lives as long as the app, so it also starts again after a failed read.
 */
class PayslipStore(
    private val repository: PayslipRepository,
    scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(StoredPayslips())
    val state: StateFlow<StoredPayslips> = _state.asStateFlow()

    /** For whoever must not mistake "not read yet" for "no payslips": the first list it gives is the database's answer. */
    val loadedPayslips: Flow<List<ParsedPayslip>> = state.filter { it.isLoaded }.map { it.payslips }.distinctUntilChanged()

    init {
        scope.launch { keepReading() }
    }

    /** Chooses a stored month; any other is ignored. */
    fun select(dateStr: String) = _state.update { if (it.holds(dateStr)) it.copy(selectedMonth = dateStr, awaitedMonth = null) else it }

    /** Chooses a month that was just saved. Until the list holds it the previous month stays, so no screen shows a third month in between. */
    fun showImported(dateStr: String) =
        _state.update { if (it.holds(dateStr)) it.copy(selectedMonth = dateStr, awaitedMonth = null) else it.copy(awaitedMonth = dateStr) }

    private suspend fun keepReading() {
        var failures = 0
        while (true) {
            try {
                return repository.getAllPayslips().collect { list ->
                    failures = 0
                    _state.update { it.with(list) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Once per run of failures, and the type only: a message can quote a row (docs/Plan/14a P10).
                if (failures == 0) Logger.e("PayslipStore", "Reading the payslips failed: ${e::class.simpleName}")
                _state.update { it.copy(hasReadFailed = true) }
            }
            delay(RETRY_PAUSES[failures.coerceAtMost(RETRY_PAUSES.lastIndex)])
            failures++
        }
    }
}

private val RETRY_PAUSES = listOf(1, 2, 4, 8, 16, 30).map { it.seconds }

private fun StoredPayslips.holds(dateStr: String?) = payslips.any { it.dateStr == dateStr }

/** What a new [list] shows: an awaited month once it is there, else the chosen one while it is there, else the latest. An empty list forgets both. */
private fun StoredPayslips.with(list: List<ParsedPayslip>): StoredPayslips {
    val next = copy(payslips = list, isLoaded = true, hasReadFailed = false)
    return when {
        list.isEmpty() -> next.copy(selectedMonth = null, awaitedMonth = null)
        next.holds(awaitedMonth) -> next.copy(selectedMonth = awaitedMonth, awaitedMonth = null)
        next.holds(selectedMonth) -> next
        else -> next.copy(selectedMonth = list.last().dateStr)
    }
}
