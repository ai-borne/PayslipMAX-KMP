package com.payslipmax.pdfparser.repository

import com.payslipmax.pdfparser.database.DatabaseTidy
import com.payslipmax.pdfparser.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/** How a wipe ended. After [BUSY] and [NOTHING_DELETED] everything is as it was; after the others the payslip data is gone. */
enum class WipeResult { DONE, BUSY, NOTHING_DELETED, PIN_KEPT, COPY_KEPT }

/**
 * Erases the officer's payslip data from this phone (docs/Plan/17 P10), in the one safe order: the data, all of it or none, then the app PIN, then
 * the private copies. With the PIN first, a wipe that failed would leave the payslips on a phone anyone can open.
 */
class DataWiper(
    private val repository: PayslipRepository,
    private val settings: AppSettingsStore,
    private val copies: PrivateCopies,
    private val gate: StoredDataGate,
    private val database: DatabaseTidy,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val _wipes = MutableStateFlow(0)

    /** How often the data was erased since the app started. A class that keeps payslip data in memory drops it when this changes. */
    val wipes: StateFlow<Int> = _wipes.asStateFlow()

    suspend fun wipe(): WipeResult = withContext(dispatcher) { gate.alone { eraseAll() } ?: WipeResult.BUSY }

    private suspend fun eraseAll(): WipeResult {
        if (!succeeds("Deleting the payslip data") { repository.clearAll() }) return WipeResult.NOTHING_DELETED
        _wipes.update { it + 1 }
        val isPinOff = succeeds("Clearing the app PIN") { settings.update { it.copy(isLockEnabled = false, appPinHash = "") } }
        val areCopiesGone = copies.clear()
        // The rows are gone either way; this also takes their old bytes out of the database's side file.
        succeeds("Tidying the database") { database.tidy() }
        return when {
            !isPinOff -> WipeResult.PIN_KEPT
            !areCopiesGone -> WipeResult.COPY_KEPT
            else -> WipeResult.DONE
        }
    }

    private suspend fun succeeds(
        what: String,
        step: suspend () -> Unit,
    ): Boolean =
        try {
            step()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The type only: a message can carry a path or quote a payslip (docs/Plan/14a P10).
            Logger.e("DataWiper", "$what failed: ${e::class.simpleName}")
            false
        }
}
