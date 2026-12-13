package com.payslipmax.pdfparser.repository

import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * WHY: on Kotlin/Native's real file calls the card image must sit in exactly one file under the fixed name, reach the share sheet from
 * that file together with the app's caption, be deleted when the sheet reports it is done, be replaced (never accumulated) by the next
 * image, and leave nothing behind when the sheet cannot open or the launch sweep runs.
 */
@OptIn(ExperimentalForeignApi::class)
class IosCardImageShareTest {
    private val dir = NSTemporaryDirectory().trimEnd('/') + "/card-" + NSUUID().UUIDString
    private val manager = NSFileManager.defaultManager

    private fun names() = (manager.contentsOfDirectoryAtPath(dir, null) as List<*>?).orEmpty().map { it as String }.sorted()

    private fun withDir(body: () -> Unit) {
        manager.createDirectoryAtPath(dir, true, null, null)
        try {
            body()
        } finally {
            manager.removeItemAtPath(dir, null)
        }
    }

    @Test
    fun theImageIsWrittenToTheFixedNameAndHandedToTheSheetFromThatFileWithTheCaption() =
        withDir {
            val offered = mutableListOf<Pair<String, String>>()
            val share = IosCardImageShare(dir, share = { path, caption, _ -> offered += path to caption })

            assertTrue(share.share(byteArrayOf(1, 2, 3), "Title").isSuccess)

            assertEquals(listOf(CARD_IMAGE_SHARE_FILE_NAME), names())
            assertEquals(listOf("$dir/$CARD_IMAGE_SHARE_FILE_NAME" to "Title"), offered)
        }

    @Test
    fun theFileIsDeletedWhenTheSheetSaysItIsDone() =
        withDir {
            val share = IosCardImageShare(dir, share = { _, _, done -> done() })

            share.share(byteArrayOf(1, 2, 3), "a")

            assertEquals(emptyList(), names())
        }

    @Test
    fun aSecondImageReplacesTheFirst() =
        withDir {
            val share = IosCardImageShare(dir, share = { _, _, _ -> })
            share.share(byteArrayOf(1), "a")
            share.share(byteArrayOf(2, 2), "b")

            assertEquals(listOf(CARD_IMAGE_SHARE_FILE_NAME), names())
        }

    @Test
    fun aSheetThatCannotOpenLeavesNothingAndTheSweepClearsALeftoverFile() =
        withDir {
            val broken = IosCardImageShare(dir, share = { _, _, _ -> error("no sheet") })
            assertTrue(broken.share(byteArrayOf(1), "a").isFailure)
            assertEquals(emptyList(), names())

            IosCardImageShare(dir, share = { _, _, _ -> }).apply {
                share(byteArrayOf(1), "a")
                sweep()
            }
            assertEquals(emptyList(), names())
        }
}
