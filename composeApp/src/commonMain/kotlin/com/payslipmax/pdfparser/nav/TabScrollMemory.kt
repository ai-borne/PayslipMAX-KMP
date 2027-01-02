package com.payslipmax.pdfparser.nav

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember

/**
 * Keeps the place of each bottom tab while another tab, a detail or the lock screen is shown (docs/Plan/17 P9); the Guide keeps its own. Each tab
 * is given its own state only. These are Compose's states, which Android saves and restores: four places, no payslip data. One
 * `SaveableStateHolder` around the tabs would also bring back everything else they mark as saveable, such as "a purchase is running".
 */
@Stable
class TabScrollMemory internal constructor(
    val dashboard: ScrollState,
    val history: LazyListState,
    val insights: LazyListState,
    val settings: ScrollState,
)

/** Call it above the lock screen, or a lock would drop the places. */
@Composable
fun rememberTabScrollMemory(): TabScrollMemory {
    val dashboard = rememberScrollState()
    val history = rememberLazyListState()
    val insights = rememberLazyListState()
    val settings = rememberScrollState()
    return remember(dashboard, history, insights, settings) { TabScrollMemory(dashboard, history, insights, settings) }
}
