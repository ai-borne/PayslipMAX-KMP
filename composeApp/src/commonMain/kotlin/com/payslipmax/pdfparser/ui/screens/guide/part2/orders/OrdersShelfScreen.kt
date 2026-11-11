package com.payslipmax.pdfparser.ui.screens.guide.part2.orders

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import com.payslipmax.pdfparser.part2.domain.ChainState
import com.payslipmax.pdfparser.part2.domain.ShelfRow
import com.payslipmax.pdfparser.ui.components.AccentStripeCard
import com.payslipmax.pdfparser.ui.components.AccentStripeCardShape
import com.payslipmax.pdfparser.ui.components.ScreenBackHeader
import com.payslipmax.pdfparser.ui.screens.guide.part2.Part2ListPadding
import com.payslipmax.pdfparser.ui.screens.guide.part2.Part2Panel
import com.payslipmax.pdfparser.ui.screens.guide.part2.Part2SectionHeader
import com.payslipmax.pdfparser.ui.screens.guide.part2.bank.chainTint
import com.payslipmax.pdfparser.ui.screens.guide.preclaim.PreClaimDates
import com.payslipmax.pdfparser.ui.theme.AppDimensions
import com.payslipmax.pdfparser.ui.theme.BankColors
import com.payslipmax.pdfparser.ui.theme.OrderStrings

/** The orders shelf: a lens panel, then one ribbon per order, newest order number first (orders with no number last). */
@Composable
internal fun OrdersShelfScreen(
    shelf: List<ShelfRow>,
    onOpen: (String) -> Unit,
    onLens: (orders: Boolean) -> Unit,
    onBack: () -> Unit,
    listState: LazyListState,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        ScreenBackHeader(title = OrderStrings.shelfTitle, onBack = onBack)
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = Part2ListPadding, verticalArrangement = Arrangement.spacedBy(AppDimensions.SpacingMedium)) {
            item(key = "lens") { Part2Panel { OrdersLens(ordersSelected = true, onSelect = onLens) } }
            if (shelf.isEmpty()) item(key = "empty") { Text(OrderStrings.shelfEmpty, style = MaterialTheme.typography.bodyMedium) }
            if (shelf.isNotEmpty()) item(key = "heading") { Part2SectionHeader(OrderStrings.ordersSection, shelf.size, BankColors.attached()) }
            items(shelf.size, key = { shelf[it].order.id }) { ShelfRowView(shelf[it], onOpen) }
        }
    }
}

/** One order as a ribbon: the stripe is the waiting colour while the chain of last-order numbers has a gap, the attached colour otherwise. */
@Composable
private fun ShelfRowView(
    row: ShelfRow,
    onOpen: (String) -> Unit,
) {
    val gap = row.chain == ChainState.MISSING
    AccentStripeCard(
        accent = if (gap) BankColors.waiting() else BankColors.attached(),
        modifier = Modifier.clip(AccentStripeCardShape).clickable(role = Role.Button) { onOpen(row.order.id) },
    ) {
        Column(modifier = Modifier.weight(1f).padding(AppDimensions.PaddingMedium), verticalArrangement = Arrangement.spacedBy(AppDimensions.SpacingTiny)) {
            Text(OrderStrings.orderHeading(row.order.orderNo), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(row.order.orderDate?.let(PreClaimDates::format) ?: OrderStrings.noOrderDate, style = MaterialTheme.typography.bodyMedium)
            Text(OrderStrings.counter(row.completeness), style = MaterialTheme.typography.bodyMedium)
            if (gap) Text(OrderStrings.checkChain, style = MaterialTheme.typography.labelLarge, color = chainTint(), fontWeight = FontWeight.SemiBold)
        }
    }
}
