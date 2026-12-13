package com.payslipmax.pdfparser.repository

import org.junit.After
import org.junit.Before
import org.junit.Test
import java.io.File
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * WHY: on the real files, the card image must be written to the one fixed name in the private cache, be the file the share sheet is
 * given together with the app's caption, be replaced (never accumulated) by the next image, leave nothing behind when the sheet cannot
 * open, be cleared by the launch sweep, and live beside an order page without either share deleting the other's file.
 */
class AndroidCardImageShareTest {
    private lateinit var dir: File
    private val offered = mutableListOf<Pair<File, String>>()

    @Before
    fun make() {
        dir =
            File.createTempFile("cache", "").apply {
                delete()
                mkdirs()
            }
    }

    @After
    fun remove() {
        dir.deleteRecursively()
    }

    private fun names() = dir.list().orEmpty().sorted()

    private fun share(sheet: (File, String) -> Unit = { file, caption -> offered += file to caption }) = AndroidCardImageShare(cacheDir = { dir }, share = sheet)

    @Test
    fun theImageIsWrittenToTheFixedNameAndThatFileAndTheCaptionAreWhatTheSheetIsGiven() {
        assertTrue(share().share(byteArrayOf(1, 2, 3), "Title").isSuccess)

        assertEquals(listOf(CARD_IMAGE_SHARE_FILE_NAME), names())
        assertEquals(listOf(CARD_IMAGE_SHARE_FILE_NAME to "Title"), offered.map { it.first.name to it.second })
        assertContentEquals(byteArrayOf(1, 2, 3), offered.single().first.readBytes())
    }

    @Test
    fun aSecondImageReplacesTheFirstSoNothingAccumulatesInTheCache() {
        val image = share()
        image.share(byteArrayOf(1), "a")
        image.share(byteArrayOf(2, 2), "b")

        assertEquals(listOf(CARD_IMAGE_SHARE_FILE_NAME), names())
        assertContentEquals(byteArrayOf(2, 2), File(dir, CARD_IMAGE_SHARE_FILE_NAME).readBytes())
    }

    @Test
    fun aSheetThatCannotOpenLeavesNoImageInTheCache() {
        val failure = share { _, _ -> error("no sheet") }.share(byteArrayOf(1), "a").exceptionOrNull()

        assertTrue(failure is CardImageShareException)
        assertEquals(emptyList(), names())
    }

    @Test
    fun theLaunchSweepClearsAnImageAKilledProcessLeft() {
        val image = share()
        image.share(byteArrayOf(1), "a")

        image.sweep()

        assertEquals(emptyList(), names())
    }

    @Test
    fun anOrderPageShareAndACardImageShareNeverDeleteEachOthersFile() {
        // Each share clears only its own name before writing; one shared name would let a page share delete an image mid-send.
        share().share(byteArrayOf(1), "a")
        AndroidPageShare(cacheDir = { dir }, share = {}).share(byteArrayOf(2))
        share().share(byteArrayOf(3), "b")

        assertEquals(listOf(CARD_IMAGE_SHARE_FILE_NAME, PAGE_SHARE_FILE_NAME).sorted(), names())
    }
}
