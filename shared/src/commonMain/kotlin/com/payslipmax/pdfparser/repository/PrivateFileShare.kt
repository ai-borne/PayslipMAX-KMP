package com.payslipmax.pdfparser.repository

import kotlin.coroutines.cancellation.CancellationException

/**
 * The one algorithm every private-file share follows (an order page, a rule card image): clear the old file, then [writeAndPresent]
 * writes the new one and opens the share sheet on it. Any failure clears the file at once and returns [failure], whose message names no
 * path; a cancellation clears it too and is rethrown, so a coroutine that left the screen stays cancelled and leaves nothing behind.
 */
internal fun shareThroughPrivateFile(
    sweep: () -> Unit,
    writeAndPresent: () -> Unit,
    failure: () -> Exception,
): Result<Unit> {
    sweep()
    return try {
        writeAndPresent()
        Result.success(Unit)
    } catch (e: CancellationException) {
        sweep()
        throw e
    } catch (e: Exception) {
        sweep()
        Result.failure(failure())
    }
}
