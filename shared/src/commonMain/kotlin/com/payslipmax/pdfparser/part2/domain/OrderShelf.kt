package com.payslipmax.pdfparser.part2.domain

import com.payslipmax.pdfparser.guide.preclaim.DutyDays

/** One order on the shelf: the order, how many of its casualties are in the Bank and whether the order it quotes is. */
data class ShelfRow(val order: VaultOrder, val completeness: OrderCompleteness, val chain: ChainState)

/** The shelf: the same data as the Bank, seen by order. Text rows, newest order number first; orders with no number last, newest date first. */
object OrderShelf {
    fun view(
        orders: List<VaultOrder>,
        entries: List<BankEntry>,
    ): List<ShelfRow> =
        orders
            .sortedWith(
                compareBy<VaultOrder, String?>(OrderNumberOrder) { it.orderNo }
                    .thenByDescending { it.orderDate?.let(DutyDays::dayNumber) ?: Long.MIN_VALUE }
                    .thenByDescending { it.createdAt }
                    .thenBy { it.id },
            )
            .map { ShelfRow(it, OrderCompleteness.of(it, entries), ChainCheck.of(it, orders)) }
}
