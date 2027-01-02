package com.payslipmax.pdfparser.repository

import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory

internal actual fun privateFileRoot(): String? = NSTemporaryDirectory().trimEnd('/')

@OptIn(ExperimentalForeignApi::class)
internal actual fun writePrivateFile(
    path: String,
    bytes: ByteArray,
) {
    NSFileManager.defaultManager.createDirectoryAtPath(path.substringBeforeLast('/'), withIntermediateDirectories = true, attributes = null, error = null)
    FileBackupSink(path).use { it.write(bytes) }
}

@OptIn(ExperimentalForeignApi::class)
internal actual fun deletePrivateFile(path: String): Boolean {
    val files = NSFileManager.defaultManager
    files.removeItemAtPath(path, null)
    return !files.fileExistsAtPath(path)
}

@OptIn(ExperimentalForeignApi::class)
internal actual fun privateFileNames(folder: String): List<String> =
    NSFileManager.defaultManager.contentsOfDirectoryAtPath(folder, null).orEmpty().filterIsInstance<String>()

/** None: VisionKit hands its pages over in memory. */
internal actual fun platformLeftovers(): List<PrivateCopy> = emptyList()
