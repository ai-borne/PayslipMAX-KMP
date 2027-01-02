package com.payslipmax.pdfparser.repository

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** WHY (docs/Plan/17 P10): a wipe tells the officer whether a copy is still on the phone, so one stubborn file must be reported and must not save the others. */
class PrivateCopiesTest {
    private val swept = mutableListOf<String>()

    private fun kind(
        name: String,
        answer: () -> Boolean,
    ) = object : PrivateCopy {
        override fun sweep(): Boolean {
            swept += name
            return answer()
        }
    }

    @Test
    fun everyKindIsSweptAlsoAfterOneThatFails() {
        val copies = PrivateCopies(listOf(kind("broken") { error("/data/made/up") }, kind("stays") { false }, kind("goes") { true }))

        assertFalse(copies.clear())

        assertEquals(listOf("broken", "stays", "goes"), swept)
    }

    @Test
    fun itSaysWhenNothingIsLeft() = assertTrue(PrivateCopies(listOf(kind("a") { true }, kind("b") { true })).clear())
}
