package com.payslipmax.pdfparser.repository

import kotlinx.coroutines.CancellationException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * WHY: a shared rule card image (plan 25) leaves the app only because the officer tapped Share image. Like an order page it must sit in
 * exactly one private file under a fixed name, so images never pile up in the cache; the sheet must get that file and the caption the
 * app built (title, authority when Premium, store links), nothing else; a failed write, a sheet that cannot open or a cancelled share
 * must leave nothing behind; and the launch sweep must clear what a killed process left.
 */
class CardImageShareTest {
    private class MemoryCardImageShare(
        private val sheetOpens: Boolean = true,
        private val diskWorks: Boolean = true,
        private val cancelled: Boolean = false,
        private val appends: Boolean = false,
    ) : FileCardImageShare() {
        val files = mutableMapOf<String, ByteArray>()
        val captions = mutableListOf<String>()

        override val path = "cache/$CARD_IMAGE_SHARE_FILE_NAME"

        override fun write(png: ByteArray) {
            check(diskWorks)
            files[path] = if (appends) (files[path] ?: ByteArray(0)) + png else png.copyOf()
        }

        override fun present(
            path: String,
            caption: String,
        ) {
            if (cancelled) throw CancellationException("left the screen")
            check(sheetOpens)
            captions += caption
        }

        override fun delete(path: String): Boolean {
            files.remove(path)
            return true
        }
    }

    @Test
    fun theImageIsWrittenToTheOneFixedFileAndTheSheetOpensOnItWithTheCaption() {
        val share = MemoryCardImageShare()

        assertTrue(share.share(byteArrayOf(1, 2, 3), "Title\nAuthority: X").isSuccess)

        assertEquals(setOf("cache/PayslipMax-rule.png"), share.files.keys)
        assertContentEquals(byteArrayOf(1, 2, 3), share.files.getValue("cache/$CARD_IMAGE_SHARE_FILE_NAME"))
        assertEquals(listOf("Title\nAuthority: X"), share.captions)
    }

    @Test
    fun aSecondImageReplacesTheFirstSoImagesNeverPileUpInTheCache() {
        val share = MemoryCardImageShare()
        share.share(byteArrayOf(1), "a")
        share.share(byteArrayOf(2), "b")

        assertEquals(1, share.files.size)
        assertContentEquals(byteArrayOf(2), share.files.getValue("cache/$CARD_IMAGE_SHARE_FILE_NAME"))
    }

    @Test
    fun theOldImageIsClearedBeforeWritingSoAWriterThatAppendsStillSendsOnlyTheNewOne() {
        // Today both platform writers truncate; the clear-first rule keeps that true for any writer, so two cards never mix in one file.
        val share = MemoryCardImageShare(appends = true)
        share.share(byteArrayOf(1, 1), "a")
        share.share(byteArrayOf(2), "b")

        assertContentEquals(byteArrayOf(2), share.files.getValue("cache/$CARD_IMAGE_SHARE_FILE_NAME"))
    }

    @Test
    fun aSheetThatCannotOpenLeavesNoImageBehind() {
        val share = MemoryCardImageShare(sheetOpens = false)

        assertTrue(share.share(byteArrayOf(1, 2, 3), "a").isFailure)

        assertTrue(share.files.isEmpty(), "an image nobody was offered must not stay on disk")
    }

    @Test
    fun aWriteThatFailsSaysSoWithoutNamingAPath() {
        val failure = MemoryCardImageShare(diskWorks = false).share(byteArrayOf(1), "a").exceptionOrNull()

        assertEquals("The image could not be shared.", failure?.message)
        assertTrue(failure is CardImageShareException)
    }

    @Test
    fun aCancelledShareStillClearsTheFileAndStaysCancelled() {
        val share = MemoryCardImageShare(cancelled = true)

        assertFailsWith<CancellationException> { share.share(byteArrayOf(1), "a") }

        assertTrue(share.files.isEmpty(), "cancellation must not leave the image behind")
    }

    @Test
    fun theLaunchSweepClearsAnImageAKilledProcessLeft() {
        val share = MemoryCardImageShare()
        share.share(byteArrayOf(1), "a")

        share.sweep()

        assertNull(share.files["cache/$CARD_IMAGE_SHARE_FILE_NAME"])
    }
}
