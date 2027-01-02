package com.payslipmax.pdfparser.testing

import com.payslipmax.pdfparser.repository.CardImageShare
import com.payslipmax.pdfparser.repository.CardImageShareException

/** A card image share that keeps what it was handed in memory, so a test can say "this image and this caption went to the sheet, and only those". */
class FakeCardImageShare : CardImageShare {
    /** Copies of every image and caption handed to the share sheet, in order; the real thing is told to forget the bytes at once, a test copy is not. */
    val shared = mutableListOf<Pair<ByteArray, String>>()
    var fails = false
    var sweepCount = 0
        private set

    override fun share(
        png: ByteArray,
        caption: String,
    ): Result<Unit> {
        if (fails) return Result.failure(CardImageShareException())
        shared += png.copyOf() to caption
        return Result.success(Unit)
    }

    override fun sweep(): Boolean {
        sweepCount++
        return true
    }
}
