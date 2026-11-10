package com.payslipmax.pdfparser.ui.screens.guide.part2.orders

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import com.payslipmax.pdfparser.part2.domain.BankEntry
import com.payslipmax.pdfparser.part2.domain.ChainState
import com.payslipmax.pdfparser.ui.components.ScreenBackHeader
import com.payslipmax.pdfparser.ui.screens.CardTint
import com.payslipmax.pdfparser.ui.screens.guide.part2.Part2Banner
import com.payslipmax.pdfparser.ui.screens.guide.part2.Part2ListPadding
import com.payslipmax.pdfparser.ui.screens.guide.part2.Part2Panel
import com.payslipmax.pdfparser.ui.screens.guide.part2.Part2SectionHeader
import com.payslipmax.pdfparser.ui.screens.guide.part2.bank.bankShortcut
import com.payslipmax.pdfparser.ui.screens.guide.part2.bank.chainTint
import com.payslipmax.pdfparser.ui.screens.guide.preclaim.PreClaimDates
import com.payslipmax.pdfparser.ui.theme.AppDimensions
import com.payslipmax.pdfparser.ui.theme.OrderStrings

/** What the order screen needs from outside. [canEdit] is false for a lapsed officer: pages and casualties are shown and the order can be deleted, nothing more. */
internal class OrderActions(
    val canEdit: Boolean,
    val nameOf: (String) -> String?,
    val onAddPages: () -> Unit,
    val onUnlock: (String) -> Unit,
    val onDeletePage: (String) -> Unit,
    val onDeleteOrder: () -> Unit,
    val onOpenEntry: (String) -> Unit,
    val onBack: () -> Unit,
    val readPage: PageReader,
    val onBank: (() -> Unit)? = null,
    val onSharePage: ((String) -> Unit)? = null,
    val shareMessage: String? = null,
)

/** One scanned order, as panels: its number, date, counter and chain check; its pages; the casualties on it; and Delete. */
@Composable
internal fun OrderScreen(
    state: OrderState,
    actions: OrderActions,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        ScreenBackHeader(title = OrderStrings.orderTitle, onBack = actions.onBack, trailing = bankShortcut(actions.onBank))
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = Part2ListPadding, verticalArrangement = Arrangement.spacedBy(AppDimensions.SpacingMedium)) {
            item(key = "label") { Text(OrderStrings.referenceCopy, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            item(key = "summary") { Summary(state) }
            item(key = "pages") { PagesPanel(state, actions) }
            item(key = "casualties") { CasualtiesPanel(state, actions) }
            item(key = "delete") { DeleteOrder(actions.onDeleteOrder) }
        }
    }
}

@Composable
private fun Summary(state: OrderState) {
    val order = state.order
    Part2Panel(tint = CardTint.Accent) {
        Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpacingTiny)) {
            Text(OrderStrings.orderHeading(order?.orderNo), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(order?.orderDate?.let(PreClaimDates::format) ?: OrderStrings.noOrderDate, style = MaterialTheme.typography.bodyMedium)
            Text(OrderStrings.counter(state.completeness), style = MaterialTheme.typography.bodyMedium)
        }
        val quoted = order?.lastOrderNo
        if (state.chain == ChainState.MISSING && quoted != null) Part2Banner(OrderStrings.chainMissing(quoted.trim()), chainTint())
    }
}

@Composable
private fun PagesPanel(
    state: OrderState,
    actions: OrderActions,
) {
    Part2Panel {
        Part2SectionHeader(OrderStrings.pagesHeading, state.pages.size)
        PagesBody(state, actions)
    }
}

@Composable
private fun CasualtiesPanel(
    state: OrderState,
    actions: OrderActions,
) {
    Part2Panel {
        Part2SectionHeader(OrderStrings.casualtiesHeading, state.casualties.size)
        state.casualties.forEachIndexed { index, entry ->
            if (index > 0) HorizontalDivider()
            key(entry.id) { CasualtyRow(entry, state.canUnlink && actions.canEdit, actions) }
        }
    }
}

@Composable
private fun CasualtyRow(
    entry: BankEntry,
    canUnlink: Boolean,
    actions: OrderActions,
) {
    Column(modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { actions.onOpenEntry(entry.id) }, verticalArrangement = Arrangement.spacedBy(AppDimensions.SpacingTiny)) {
        Text(entry.code, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        actions.nameOf(entry.code)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Text(PreClaimDates.format(entry.from), style = MaterialTheme.typography.bodySmall)
        if (canUnlink) TextButton(onClick = { actions.onUnlock(entry.id) }) { Text(OrderStrings.unlink) }
    }
}

@Composable
private fun DeleteOrder(onDelete: () -> Unit) {
    var confirming by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { confirming = true }, modifier = Modifier.fillMaxWidth()) { Text(OrderStrings.deleteOrder) }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(OrderStrings.deleteOrder) },
            text = { Text(OrderStrings.deleteOrderBody) },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    onDelete()
                }) { Text(OrderStrings.confirm) }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text(OrderStrings.cancel) } },
        )
    }
}
