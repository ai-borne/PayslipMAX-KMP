package com.payslipmax.pdfparser.repository

/**
 * Hands one Guide rule card image (plan 25), with the caption the app built for it, to the platform share sheet. Only the officer's tap
 * on Share image reaches this; the app sends nothing anywhere itself and reports nothing about it (D10). The image is a PNG in the app's
 * private cache or temporary directory under one fixed name; like an order page it stays until the next share or launch on Android
 * (the sheet cannot say when its target has finished reading) and is deleted when the sheet closes on iOS. A failure removes it at once.
 */
interface CardImageShare {
    /**
     * Writes [png] to the private file and opens the share sheet on it with [caption] beside it. The caller zeroes [png] afterwards;
     * nothing here keeps it. The two parameters are the whole input on purpose: no note, figure or name has a way in.
     */
    fun share(
        png: ByteArray,
        caption: String,
    ): Result<Unit>

    /** Deletes an image file a share sheet or a killed process left behind. */
    fun sweep()
}

/** The one name the shared image has on every platform; it is also the name the share target sees. */
const val CARD_IMAGE_SHARE_FILE_NAME = "PayslipMax-rule.png"

/** Any trouble with the image file or the share sheet; the cause is dropped on purpose because an I/O message can carry a path. */
class CardImageShareException : Exception("The image could not be shared.")

expect fun provideCardImageShare(): CardImageShare

/** The rules every platform shares (the same as an order page's); a platform supplies where the file is and how to write, present and delete it. */
abstract class FileCardImageShare : CardImageShare {
    protected abstract val path: String

    protected abstract fun write(png: ByteArray)

    protected abstract fun present(
        path: String,
        caption: String,
    )

    protected abstract fun delete(path: String)

    override fun share(
        png: ByteArray,
        caption: String,
    ): Result<Unit> =
        shareThroughPrivateFile(::sweep, {
            write(png)
            present(path, caption)
        }, ::CardImageShareException)

    override fun sweep() {
        runCatching { delete(path) }
    }
}
