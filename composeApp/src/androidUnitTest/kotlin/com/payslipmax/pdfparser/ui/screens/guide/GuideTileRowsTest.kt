package com.payslipmax.pdfparser.ui.screens.guide

import kotlin.test.Test
import kotlin.test.assertEquals

/** The TA/DA calculator must stand alone across the full width, whatever the number of area tiles before it; the areas stay in pairs. */
class GuideTileRowsTest {
    private fun tile(
        key: String,
        fullWidth: Boolean = false,
    ) = GuideGridItem(key, "e", key, "s", {}, fullWidth = fullWidth)

    @Test
    fun `a full-width tile gets a row of its own after an even number of areas`() {
        val rows = guideTileRows(listOf(tile("a"), tile("b"), tile("c"), tile("d"), tile("calc", fullWidth = true)))
        assertEquals(listOf(listOf("a", "b"), listOf("c", "d"), listOf("calc")), rows.map { r -> r.map { it.key } })
    }

    @Test
    fun `a full-width tile never shares a row with an odd last area`() {
        val rows = guideTileRows(listOf(tile("a"), tile("b"), tile("c"), tile("calc", fullWidth = true)))
        assertEquals(listOf(listOf("a", "b"), listOf("c"), listOf("calc")), rows.map { r -> r.map { it.key } })
    }

    @Test
    fun `without a full-width tile the grid is plain pairs`() {
        val rows = guideTileRows(listOf(tile("a"), tile("b"), tile("c")))
        assertEquals(listOf(listOf("a", "b"), listOf("c")), rows.map { r -> r.map { it.key } })
    }
}
