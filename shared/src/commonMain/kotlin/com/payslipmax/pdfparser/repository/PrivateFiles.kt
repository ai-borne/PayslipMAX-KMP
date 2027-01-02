package com.payslipmax.pdfparser.repository

/** Where private copies live: the app's cache on Android, its temporary directory on iOS. Null before Android has started the app. */
internal expect fun privateFileRoot(): String?

/** Writes [bytes] to [path] and makes the folders above it. Throws when it cannot. */
internal expect fun writePrivateFile(
    path: String,
    bytes: ByteArray,
)

/** Deletes the file or the whole folder at [path]. True when nothing is there any more, also when nothing was. */
internal expect fun deletePrivateFile(path: String): Boolean

/** The names directly inside [folder]; none when there is no such folder. */
internal expect fun privateFileNames(folder: String): List<String>

/** What the phone's own tools leave in our cache, which no class of the app wrote. */
internal expect fun platformLeftovers(): List<PrivateCopy>
