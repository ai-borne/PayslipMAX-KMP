package com.payslipmax.pdfparser.repository

/** One kind of plain file this app writes in its private cache (Android) or temporary directory (iOS), for another app or a viewer to read. */
interface PrivateCopy {
    /** Deletes every file of this kind that a share sheet, a viewer or a killed process left behind. True when none is left. */
    fun sweep(): Boolean
}

/**
 * Clears every private copy the app may have left (docs/Plan/17 P10): once at each fresh start, and at a wipe. Never on a mere rebuild of the
 * screen: a viewer or a share target may still be reading its copy.
 */
class PrivateCopies(
    private val kinds: List<PrivateCopy>,
) {
    /** True when nothing is left. One kind that fails does not save the others. */
    fun clear(): Boolean = kinds.map { kind -> runCatching { kind.sweep() }.getOrDefault(false) }.all { it }
}
