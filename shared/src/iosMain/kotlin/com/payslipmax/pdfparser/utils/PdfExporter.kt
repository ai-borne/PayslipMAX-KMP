package com.payslipmax.pdfparser.utils

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import platform.CoreGraphics.CGPointMake
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.UIKit.NSFontAttributeName
import platform.UIKit.UIFont
import platform.UIKit.UIGraphicsPDFRenderer
import platform.UIKit.UIGraphicsPDFRendererContext
import platform.UIKit.drawAtPoint
import platform.UIKit.sizeWithAttributes
import platform.posix.memcpy

@OptIn(ExperimentalForeignApi::class)
internal actual fun renderLetterPdf(
    title: String,
    body: String,
): ByteArray {
    val titleAttrs = mapOf<Any?, Any?>(NSFontAttributeName to UIFont.boldSystemFontOfSize(PdfLayoutSpec.TITLE_FONT_SIZE.toDouble()))
    val bodyAttrs = mapOf<Any?, Any?>(NSFontAttributeName to UIFont.systemFontOfSize(PdfLayoutSpec.BODY_FONT_SIZE.toDouble()))

    val bounds = CGRectMake(0.0, 0.0, PdfLayoutSpec.PAGE_WIDTH.toDouble(), PdfLayoutSpec.PAGE_HEIGHT.toDouble())
    val data =
        UIGraphicsPDFRenderer(bounds = bounds).PDFDataWithActions { ctx ->
            renderPages(ctx, PdfLetterFormatter.contentLines(title, body), titleAttrs, bodyAttrs)
        }
    val bytes = ByteArray(data.length.toInt())
    if (bytes.isNotEmpty()) bytes.usePinned { memcpy(it.addressOf(0), data.bytes, data.length) }
    return bytes
}

internal actual fun presentLetterPdf(
    path: String,
    title: String,
    onDone: () -> Unit,
) = presentIosShare(listOf(NSURL.fileURLWithPath(path)), onDone)

@OptIn(ExperimentalForeignApi::class)
private fun renderPages(
    ctx: UIGraphicsPDFRendererContext?,
    lines: List<PdfLine>,
    titleAttrs: Map<Any?, Any?>,
    bodyAttrs: Map<Any?, Any?>,
) {
    ctx ?: return
    ctx.beginPage()
    var y = PdfLayoutSpec.MARGIN.toDouble()
    for (line in lines) {
        val attrs = if (line.isTitle) titleAttrs else bodyAttrs
        val wrapped = PdfLetterFormatter.wrapLine(line.text, PdfLayoutSpec.contentWidth.toDouble()) { measureWidth(it, attrs) }
        for (visual in wrapped) {
            if (y + PdfLayoutSpec.LINE_HEIGHT > PdfLayoutSpec.contentBottom) {
                ctx.beginPage()
                y = PdfLayoutSpec.MARGIN.toDouble()
            }
            (visual as Any as NSString).drawAtPoint(CGPointMake(PdfLayoutSpec.MARGIN.toDouble(), y), withAttributes = attrs)
            y += PdfLayoutSpec.LINE_HEIGHT
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun measureWidth(
    text: String,
    attrs: Map<Any?, Any?>,
): Double = (text as Any as NSString).sizeWithAttributes(attrs).useContents { width }
