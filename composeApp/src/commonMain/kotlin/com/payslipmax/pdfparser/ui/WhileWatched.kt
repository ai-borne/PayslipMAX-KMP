package com.payslipmax.pdfparser.ui

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingCommand
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest

/**
 * For a `stateIn` over payslip data: like `WhileSubscribed(UI_STOP_TIMEOUT_MS)` it reads only while a screen watches and keeps the last value in
 * between, but at each of the [wipes] it goes back to its first value and reads afresh (docs/Plan/17 P10). Written out instead of built on
 * `WhileSubscribed`, which would not start reading again after a reset while it is already running.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun whileWatched(wipes: StateFlow<Int>): SharingStarted =
    SharingStarted { watchers ->
        var heard = wipes.value
        combine(watchers.map { it > 0 }.distinctUntilChanged(), wipes, ::Pair).transformLatest { (isWatched, wipe) ->
            if (wipe != heard) {
                emit(SharingCommand.STOP_AND_RESET_REPLAY_CACHE)
                heard = wipe
            }
            if (isWatched) {
                emit(SharingCommand.START)
            } else {
                delay(UI_STOP_TIMEOUT_MS)
                emit(SharingCommand.STOP)
            }
        }
    }
