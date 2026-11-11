package com.payslipmax.pdfparser.ui.screens.guide.part2.orders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.payslipmax.pdfparser.ui.theme.AppDimensions
import com.payslipmax.pdfparser.ui.theme.OrderStrings

/** The two lenses on the same data: by casualty (the Bank list) or by order (the shelf). */
@Composable
internal fun OrdersLens(
    ordersSelected: Boolean,
    onSelect: (orders: Boolean) -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpacingSmall)) {
        FilterChip(selected = !ordersSelected, onClick = { onSelect(false) }, label = { LensLabel(OrderStrings.lensEntries) }, modifier = Modifier.weight(1f))
        FilterChip(selected = ordersSelected, onClick = { onSelect(true) }, label = { LensLabel(OrderStrings.lensOrders) }, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun LensLabel(text: String) {
    Text(text, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
}
