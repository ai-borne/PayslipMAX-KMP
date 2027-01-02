package com.payslipmax.pdfparser.utils

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import java.io.ByteArrayOutputStream
import java.io.File

internal actual fun renderLetterPdf(
    title: String,
    body: String,
): ByteArray {
    val titlePaint =
        Paint().apply {
            textSize = PdfLayoutSpec.TITLE_FONT_SIZE.toFloat()
            isFakeBoldText = true
            isAntiAlias = true
        }
    val bodyPaint =
        Paint().apply {
            textSize = PdfLayoutSpec.BODY_FONT_SIZE.toFloat()
            isAntiAlias = true
        }

    val document = PdfDocument()
    try {
        renderPages(document, PdfLetterFormatter.contentLines(title, body), titlePaint, bodyPaint)
        return ByteArrayOutputStream().also { document.writeTo(it) }.toByteArray()
    } finally {
        document.close()
    }
}

internal actual fun presentLetterPdf(
    path: String,
    title: String,
    onDone: () -> Unit,
) = shareLetterFile(File(path), title)

private fun renderPages(
    document: PdfDocument,
    lines: List<PdfLine>,
    titlePaint: Paint,
    bodyPaint: Paint,
) {
    var pageNum = 1
    var page = document.startPage(pageInfo(pageNum))
    var canvas = page.canvas
    var y = PdfLayoutSpec.MARGIN + PdfLayoutSpec.LINE_HEIGHT

    for (line in lines) {
        val paint = if (line.isTitle) titlePaint else bodyPaint
        val wrapped = PdfLetterFormatter.wrapLine(line.text, PdfLayoutSpec.contentWidth.toDouble()) { paint.measureText(it).toDouble() }
        for (visual in wrapped) {
            if (y > PdfLayoutSpec.contentBottom) {
                document.finishPage(page)
                pageNum += 1
                page = document.startPage(pageInfo(pageNum))
                canvas = page.canvas
                y = PdfLayoutSpec.MARGIN + PdfLayoutSpec.LINE_HEIGHT
            }
            canvas.drawText(visual, PdfLayoutSpec.MARGIN.toFloat(), y.toFloat(), paint)
            y += PdfLayoutSpec.LINE_HEIGHT
        }
    }
    document.finishPage(page)
}

private fun pageInfo(pageNum: Int): PdfDocument.PageInfo =
    PdfDocument.PageInfo.Builder(PdfLayoutSpec.PAGE_WIDTH, PdfLayoutSpec.PAGE_HEIGHT, pageNum).create()
