package com.payslipmax.pdfparser.part2.domain

import com.payslipmax.pdfparser.guide.preclaim.CalendarDate
import com.payslipmax.pdfparser.testing.SyntheticBank
import kotlin.test.Test
import kotlin.test.assertEquals

/** WHY: the shelf is how an officer finds the paper for a casualty by its order, so the order of rows must be predictable. */
class OrderShelfTest {
    private fun order(
        id: String,
        date: CalendarDate?,
        no: String? = "SYN/$id",
        last: String? = null,
        expected: Int? = null,
    ) = VaultOrder(id, no, date, 10L, 20L, expected, last)

    @Test
    fun rowsRunNewestOrderNumberFirstAndNumbersCompareAsNumbers() {
        val shelf =
            OrderShelf.view(
                listOf(order("a", CalendarDate(2025, 1, 5), no = "999"), order("b", CalendarDate(2026, 2, 1), no = "1349"), order("c", CalendarDate(2026, 9, 9), no = "1350")),
                emptyList(),
            )

        assertEquals(listOf("c", "b", "a"), shelf.map { it.order.id })
    }

    @Test
    fun ordersWithNoNumberGoLastNewestDateFirst() {
        val shelf =
            OrderShelf.view(
                listOf(order("u1", CalendarDate(2024, 3, 3), no = null), order("n", null, no = "5"), order("u2", CalendarDate(2025, 3, 3), no = null)),
                emptyList(),
            )

        assertEquals(listOf("n", "u2", "u1"), shelf.map { it.order.id })
    }

    @Test
    fun aRowCarriesItsCounterAndItsChainState() {
        val orders = listOf(order("o1", CalendarDate(2026, 3, 1), expected = 4, last = "SYN/gone"), order("o2", CalendarDate(2026, 2, 1)))
        val entries = listOf(SyntheticBank.entry("e1", orderId = "o1"), SyntheticBank.entry("e2", orderId = "o1"), SyntheticBank.entry("e3", orderId = "o2"))

        val row = OrderShelf.view(orders, entries).first { it.order.id == "o1" }

        assertEquals(OrderCompleteness(2, 4), row.completeness)
        assertEquals(ChainState.MISSING, row.chain)
    }
}
