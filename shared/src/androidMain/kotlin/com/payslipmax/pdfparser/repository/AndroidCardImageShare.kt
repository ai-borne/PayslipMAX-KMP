package com.payslipmax.pdfparser.repository

import com.payslipmax.pdfparser.crypto.ContextHolder
import com.payslipmax.pdfparser.utils.shareCardImageFile
import java.io.File

/** The shared card image in the app's private cache, under one fixed name; see [CardImageShare] for why it stays until the next share or launch. */
class AndroidCardImageShare(
    private val cacheDir: () -> File? = { ContextHolder.context?.cacheDir },
    private val share: (File, String) -> Unit = ::shareCardImageFile,
) : FileCardImageShare() {
    override val path: String get() = File(requireNotNull(cacheDir()), CARD_IMAGE_SHARE_FILE_NAME).path

    override fun write(png: ByteArray) = File(path).writeBytes(png)

    override fun present(
        path: String,
        caption: String,
    ) = share(File(path), caption)

    override fun delete(path: String) {
        File(path).delete()
    }
}

actual fun provideCardImageShare(): CardImageShare = AndroidCardImageShare()
