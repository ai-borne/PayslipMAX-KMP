package com.payslipmax.pdfparser.utils

/** An A4 PDF of a PCDA(O) representation letter: [title] as a bold heading, [body] as the paginated text. Made on the device. */
internal expect fun renderLetterPdf(
    title: String,
    body: String,
): ByteArray

/** Opens the share sheet, headed [title], on the letter at [path]. [onDone] runs when the sheet closes; Android never says so and never calls it. */
internal expect fun presentLetterPdf(
    path: String,
    title: String,
    onDone: () -> Unit,
)
