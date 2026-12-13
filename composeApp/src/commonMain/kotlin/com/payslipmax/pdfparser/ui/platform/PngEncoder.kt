package com.payslipmax.pdfparser.ui.platform

import androidx.compose.ui.graphics.ImageBitmap

/**
 * This bitmap as PNG bytes (plan 25: the shared rule card image). The one platform step of the image share: Android compresses its
 * own bitmap, iOS encodes through Skia. Lossless, so the same pixels always give the same bytes. Slow for a full-size card: call it
 * off the main thread.
 */
expect fun ImageBitmap.encodePng(): ByteArray
