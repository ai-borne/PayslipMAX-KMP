package com.payslipmax.pdfparser.ui.platform

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import java.io.ByteArrayOutputStream

actual fun ImageBitmap.encodePng(): ByteArray {
    val bitmap = asAndroidBitmap()
    // A layer snapshot can come back as a GPU-only HARDWARE bitmap; read it into memory first so compress always has pixels.
    val readable = if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
    return ByteArrayOutputStream().use { out ->
        check(readable.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY_IGNORED, out)) { "PNG encode failed" }
        if (readable !== bitmap) readable.recycle()
        out.toByteArray()
    }
}

/** PNG is lossless, so Android ignores the quality argument; 100 states that nothing is traded away. */
private const val PNG_QUALITY_IGNORED = 100
