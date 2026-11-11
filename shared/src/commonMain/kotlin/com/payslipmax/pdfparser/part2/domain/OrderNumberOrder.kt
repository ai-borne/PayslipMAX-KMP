package com.payslipmax.pdfparser.part2.domain

/**
 * The one rule for "newest order number first", shared by the Bank list and the shelf. Part II orders run in a sequence (1349, then 1350),
 * so the first run of digits is compared as a number (999 is older than 1350, which text order gets wrong); a number with no digits sorts
 * below every numbered one, text breaking ties, and a missing number sorts last. Pure: no regex (Kotlin/Native), no clock, no state.
 */
object OrderNumberOrder : Comparator<String?> {
    private const val MAX_DIGITS = 18

    /** Newest first: a bigger number compares as "less", so a plain sort lists it on top. */
    override fun compare(
        a: String?,
        b: String?,
    ): Int {
        val ka = key(a)
        val kb = key(b)
        return when {
            ka == null && kb == null -> 0
            ka == null -> 1
            kb == null -> -1
            ka.first != kb.first -> kb.first.compareTo(ka.first)
            else -> kb.second.compareTo(ka.second)
        }
    }

    private fun key(raw: String?): Pair<Long, String>? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val digits = text.dropWhile { !it.isDigit() }.takeWhile { it.isDigit() }.take(MAX_DIGITS)
        return (digits.toLongOrNull() ?: -1L) to text
    }
}
