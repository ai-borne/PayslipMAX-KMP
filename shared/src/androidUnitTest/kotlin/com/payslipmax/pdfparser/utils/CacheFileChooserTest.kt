package com.payslipmax.pdfparser.utils

import android.content.Intent
import android.net.Uri
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * WHY: the share sheet is the only way a cache file leaves the app, so the chooser must carry exactly the one file (read-only grant),
 * the type the caller named, and a caption only when one is given: a rule card image travels with its caption (plan 25, P4), while an
 * order page and a backup file must keep sending no text at all, as they did before the caption existed.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CacheFileChooserTest {
    private val uri = Uri.parse("content://com.payslipmax.test.fileprovider/pdf_cache/PayslipMax-rule.png")

    private fun send(chooser: Intent): Intent = assertNotNull(chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java))

    @Test
    fun aCaptionedShareCarriesTheFileTheTypeAndTheCaptionWithAReadOnlyGrant() {
        val chooser = cacheFileChooser(uri, "image/png", "PayslipMax-rule.png", "Title\nAuthority: X")
        val send = send(chooser)

        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("image/png", send.type)
        assertEquals(uri, send.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java))
        assertEquals("Title\nAuthority: X", send.getStringExtra(Intent.EXTRA_TEXT))
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertFalse(send.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION != 0, "the target may read the file, never change it")
        assertTrue(chooser.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    @Test
    fun aShareWithoutACaptionSendsNoTextSoThePageAndBackupSharesAreUnchanged() {
        val send = send(cacheFileChooser(uri, "image/jpeg", "PayslipMax-order-page.jpg", null))

        assertNull(send.getStringExtra(Intent.EXTRA_TEXT))
        assertFalse(send.hasExtra(Intent.EXTRA_TEXT))
        assertEquals(uri, send.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java))
    }
}
