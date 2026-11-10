package com.payslipmax.pdfparser.part2.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * WHY: an officer files Part II orders by their running number, so the Bank must read like the file: casualties still waiting for an
 * order first (they are the ones to chase), then the attached ones with the newest order number on top and the oldest below. A sort
 * by From date would scatter one order's casualties among others, and sorting the number as text would put 999 above 1350.
 */
class BankSectionsTest {
    private val today = date(2026, 10, 30)
    private val orderIds = setOf("o1", "o2", "o3", "o4")
    private val numbers = mapOf("o1" to "999", "o2" to "1350", "o3" to "1349", "o4" to null)

    private fun view(
        vararg entries: BankEntry,
        filter: BankFilter = BankFilter.ALL,
    ) = BankIndex.view(entries.toList(), orderIds, filter, today, numbers)

    private fun ids(section: BankSection) = section.rows.map { it.entry.id }

    @Test
    fun waitingComesFirstThenAttachedByOrderNumberNewestUp() {
        val sections =
            view(
                entry("a999", date(2026, 1, 1), "o1"),
                entry("a1350", date(2026, 3, 1), "o2"),
                entry("w", date(2026, 5, 1)),
                entry("a1349", date(2026, 4, 1), "o3"),
            ).sections

        assertEquals(listOf(BankSectionKind.WAITING, BankSectionKind.ATTACHED), sections.map { it.kind })
        assertEquals(listOf("w"), ids(sections[0]))
        assertEquals(listOf("a1350", "a1349", "a999"), ids(sections[1]))
    }

    @Test
    fun numbersCompareAsNumbersNotAsText() {
        val attached = view(entry("low", date(2026, 1, 1), "o1"), entry("high", date(2026, 1, 1), "o2")).sections.single()

        assertEquals(listOf("high", "low"), ids(attached))
    }

    @Test
    fun casualtiesOfOneOrderKeepNewestFromFirstAndAnOrderWithNoNumberGoesLast() {
        val attached =
            view(
                entry("noNumber", date(2026, 9, 1), "o4"),
                entry("old", date(2026, 1, 1), "o2"),
                entry("new", date(2026, 2, 1), "o2"),
            ).sections.single()

        assertEquals(listOf("new", "old", "noNumber"), ids(attached))
        assertNull(attached.rows.last().orderNo)
    }

    @Test
    fun aRowCarriesTheNumberOfItsOrderOnlyWhileAttached() {
        val rows = view(entry("a", date(2026, 1, 1), "o2"), entry("gone", date(2026, 1, 2), "deleted")).sections.flatMap { it.rows }.associateBy { it.entry.id }

        assertEquals("1350", rows.getValue("a").orderNo)
        assertNull(rows.getValue("gone").orderNo, "a deleted order sends its casualty back to waiting, with no number")
    }

    @Test
    fun aSectionWithNoRowsIsNotListedAndTheFilterStillApplies() {
        val sections = view(entry("a", date(2026, 1, 1), "o2"), filter = BankFilter.ATTACHED).sections

        assertEquals(listOf(BankSectionKind.ATTACHED), sections.map { it.kind })
        assertEquals(emptyList(), view(filter = BankFilter.ALL).sections)
    }

    @Test
    fun theYearViewTheIndexPrintReadsIsUnchanged() {
        val v = view(entry("a", date(2026, 1, 1), "o2"), entry("b", date(2025, 1, 1)))

        assertEquals(listOf(2026, 2025), v.years.map { it.year })
    }
}
