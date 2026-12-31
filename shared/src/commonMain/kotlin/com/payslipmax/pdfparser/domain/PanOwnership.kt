package com.payslipmax.pdfparser.domain

/** What the parser stores when it finds no PAN on a payslip. It is nobody's PAN, so it proves nothing. */
const val UNREAD_PAN_PLACEHOLDER = "AR*****90G"

enum class PanCheck { MATCH, MISMATCH, PDF_PAN_UNREADABLE, NO_KNOWN_PAN }

/**
 * Whether a payslip PDF belongs to the officer who uses this app (docs/Plan/17, decision D1). Payslips print a masked PAN, so `*` stands for
 * any character. Anything in doubt is a refusal: this check is what lets "Forgot PIN" remove the PIN.
 */
object PanOwnership {
    private val PAN_SHAPE = Regex("[A-Z*]{5}[0-9*]{4}[A-Z*]")

    /** The mask on a PCDA(O) payslip leaves five characters readable; fewer in common would let strangers match. */
    private const val MIN_SHARED_CHARACTERS = 5

    fun isUsable(pan: String): Boolean = normalise(pan).let { it != UNREAD_PAN_PLACEHOLDER && PAN_SHAPE.matches(it) }

    /** The PDF must match every usable PAN in [knownPans]: if they name two officers, the app cannot tell which one is asking. */
    fun check(
        pdfPan: String,
        knownPans: List<String>,
    ): PanCheck {
        val known = knownPans.filter(::isUsable)
        return when {
            known.isEmpty() -> PanCheck.NO_KNOWN_PAN
            !isUsable(pdfPan) -> PanCheck.PDF_PAN_UNREADABLE
            known.all { samePan(normalise(it), normalise(pdfPan)) } -> PanCheck.MATCH
            else -> PanCheck.MISMATCH
        }
    }

    private fun samePan(
        a: String,
        b: String,
    ): Boolean {
        val readableInBoth = a.zip(b).filter { (x, y) -> x != '*' && y != '*' }
        return readableInBoth.size >= MIN_SHARED_CHARACTERS && readableInBoth.all { (x, y) -> x == y }
    }

    private fun normalise(pan: String): String = pan.filterNot { it.isWhitespace() }.uppercase()
}
