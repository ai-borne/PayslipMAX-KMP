package com.payslipmax.pdfparser.ui.screens.guide.part2.bank

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.payslipmax.pdfparser.guide.preclaim.CalendarDate
import com.payslipmax.pdfparser.part2.domain.BankFilter
import com.payslipmax.pdfparser.part2.domain.BankRow
import com.payslipmax.pdfparser.part2.domain.BankSection
import com.payslipmax.pdfparser.part2.domain.BankSectionKind
import com.payslipmax.pdfparser.ui.components.ScreenBackHeader
import com.payslipmax.pdfparser.ui.screens.CardTint
import com.payslipmax.pdfparser.ui.screens.guide.part2.Part2Banner
import com.payslipmax.pdfparser.ui.screens.guide.part2.Part2ListPadding
import com.payslipmax.pdfparser.ui.screens.guide.part2.Part2Panel
import com.payslipmax.pdfparser.ui.screens.guide.part2.Part2SectionHeader
import com.payslipmax.pdfparser.ui.screens.guide.part2.orders.OrdersLens
import com.payslipmax.pdfparser.ui.screens.guide.part2.orders.VaultSize
import com.payslipmax.pdfparser.ui.screens.guide.preclaim.PreClaimDates
import com.payslipmax.pdfparser.ui.theme.AppDimensions
import com.payslipmax.pdfparser.ui.theme.BankColors
import com.payslipmax.pdfparser.ui.theme.IndexStrings
import com.payslipmax.pdfparser.ui.theme.OrderStrings
import com.payslipmax.pdfparser.ui.theme.OrdersBankStrings

/** What the Bank list needs from outside: who may add, and where each tap goes. */
internal class BankActions(
    val canAdd: Boolean,
    val onAdd: () -> Unit,
    val onUnlock: () -> Unit,
    val onOpenEntry: (String) -> Unit,
    val onOpenOrder: (String) -> Unit,
    val onAttachTo: (String) -> Unit,
    val onAttach: () -> Unit,
    val printing: Boolean,
    val onPrint: () -> Unit,
    val onShelf: () -> Unit,
    val onFilter: (BankFilter) -> Unit,
    val onBack: () -> Unit,
)

/**
 * The Orders Bank, as panels: the actions, then the lens and chips, then the casualties in two groups (still waiting for an order copy,
 * then attached, newest order number on top). An empty Bank says what it is for; a lapsed officer sees everything and a note, but no Add
 * that works (it offers Premium instead). The last backup is one line at the foot. [bankRowIndex] counts these items.
 */
@Composable
internal fun BankScreen(
    state: BankUiState,
    nameOf: (String) -> String?,
    actions: BankActions,
    listState: LazyListState,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        ScreenBackHeader(title = OrdersBankStrings.title, onBack = actions.onBack)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = Part2ListPadding,
            verticalArrangement = Arrangement.spacedBy(AppDimensions.SpacingMedium),
        ) {
            item(key = "actions") { ActionsPanel(state, actions) }
            item(key = "view") { ViewPanel(state, actions) }
            VaultSize.warning(state.vaultBytes)?.let { warning -> item(key = "vault") { Part2Banner(warning, MaterialTheme.colorScheme.error) } }
            if (!actions.canAdd) item(key = "locked") { Text(OrdersBankStrings.lockedNote, style = MaterialTheme.typography.bodyMedium) }
            if (state.loaded) bankBody(state, nameOf, actions)
            item(key = "backup") { Text(backupLine(state.lastBackup), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

/** Add on top; Attach and Print side by side under it. Print is offered whenever there is something to print, to a lapsed officer too (it is their own data). */
@Composable
private fun ActionsPanel(
    state: BankUiState,
    actions: BankActions,
) {
    Part2Panel(tint = CardTint.Accent) {
        Button(onClick = if (actions.canAdd) actions.onAdd else actions.onUnlock, modifier = Modifier.fillMaxWidth()) {
            Text(if (actions.canAdd) OrdersBankStrings.addButton else OrdersBankStrings.upgrade)
        }
        val attach = actions.canAdd
        val print = state.view.all > 0
        if (attach || print) {
            Row(horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpacingSmall), modifier = Modifier.fillMaxWidth()) {
                if (attach) OutlinedButton(onClick = actions.onAttach, modifier = Modifier.weight(1f)) { Text(OrderStrings.attachTitle, textAlign = TextAlign.Center) }
                if (print) OutlinedButton(onClick = actions.onPrint, enabled = !actions.printing, modifier = Modifier.weight(1f)) { Text(IndexStrings.printButton, textAlign = TextAlign.Center) }
            }
        }
    }
}

/** The Casualties / Orders lens, and under it the filter chips once there is something to filter. */
@Composable
private fun ViewPanel(
    state: BankUiState,
    actions: BankActions,
) {
    Part2Panel {
        OrdersLens(ordersSelected = false, onSelect = { actions.onShelf() })
        if (state.loaded && state.view.all > 0) BankChips(state.view, state.filter, actions.onFilter)
    }
}

private fun LazyListScope.bankBody(
    state: BankUiState,
    nameOf: (String) -> String?,
    actions: BankActions,
) {
    if (state.unreadable > 0) item(key = "unreadable") { Text(OrdersBankStrings.unreadable(state.unreadable), style = MaterialTheme.typography.bodySmall) }
    if (state.view.all == 0) {
        item(key = "empty") { EmptyBank() }
        return
    }
    if (state.view.sections.isEmpty()) item(key = "none") { Text(OrdersBankStrings.emptyFilter, style = MaterialTheme.typography.bodyMedium) }
    state.view.sections.forEach { section ->
        item(key = "section-${section.kind}") { SectionHeading(section) }
        items(section.rows.size, key = { section.rows[it].entry.id }) { i ->
            val row = section.rows[i]
            BankRowView(row, nameOf(row.entry.code), onClick = { actions.onOpenEntry(row.entry.id) }, onStatus = statusAction(row, actions))
        }
    }
}

@Composable
private fun SectionHeading(section: BankSection) {
    val waiting = section.kind == BankSectionKind.WAITING
    Part2SectionHeader(
        title = if (waiting) OrdersBankStrings.waitingSection else OrdersBankStrings.attachedSection,
        count = section.rows.size,
        tint = if (waiting) BankColors.waiting() else BankColors.attached(),
        modifier = Modifier.padding(top = AppDimensions.SpacingSmall),
    )
}

/** The status line's own tap, from [BankStatusTap]; null leaves the tap to the card. */
private fun statusAction(
    row: BankRow,
    actions: BankActions,
): StatusAction? =
    when (val tap = BankStatusTap.of(row, actions.canAdd)) {
        is BankStatusTap.OpenOrder -> StatusAction(OrdersBankStrings.openOrderAction) { actions.onOpenOrder(tap.orderId) }
        is BankStatusTap.AttachTo -> StatusAction(OrdersBankStrings.attachOrderAction) { actions.onAttachTo(tap.entryId) }
        null -> null
    }

@Composable
private fun EmptyBank() {
    Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpacingSmall)) {
        Text(OrdersBankStrings.emptyTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(OrdersBankStrings.emptyBody, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun backupLine(date: CalendarDate?): String = date?.let { OrdersBankStrings.backupLine(PreClaimDates.format(it)) } ?: OrdersBankStrings.backupNever
