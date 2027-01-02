package com.payslipmax.pdfparser.parser

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import kotlin.test.assertIs
import kotlin.test.assertTrue

private const val MARKER = "SYNTHETICNAME"
private const val PASSWORD = "made-up-password"

/**
 * WHY: every real payslip arrives locked with a password, but the corpus starts from tokens already read, so no other test unlocks a PDF.
 * PDFBox brings Bouncy Castle (encryption) with it, and we raise that version ourselves for security fixes: this fails if a raise
 * stops locked payslips from opening, or lets one open with the wrong password.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class LockedPdfTest {
    private fun lockedPdf(
        keyLength: Int,
        aes: Boolean,
    ): ByteArray {
        PDFBoxResourceLoader.init(ApplicationProvider.getApplicationContext<Context>())
        val out = ByteArrayOutputStream()
        PDDocument().use { document ->
            val page = PDPage()
            document.addPage(page)
            PDPageContentStream(document, page).use { content ->
                content.beginText()
                content.setFont(PDType1Font.HELVETICA, 12f)
                content.newLineAtOffset(50f, 700f)
                content.showText("$MARKER Basic Pay 12345")
                content.endText()
            }
            val policy = StandardProtectionPolicy("owner-$PASSWORD", PASSWORD, AccessPermission())
            policy.encryptionKeyLength = keyLength
            policy.isPreferAES = aes
            document.protect(policy)
            document.save(out)
        }
        return out.toByteArray()
    }

    private fun assertOpensOnlyWithItsPassword(pdf: ByteArray) =
        runTest {
            val parser = PlatformPdfParser()

            val opened = parser.extractTokens(pdf, PASSWORD, "locked.pdf").getOrThrow()
            assertTrue(opened.tableTokens.any { it.text.contains(MARKER) }, "the right password must unlock the text")

            val refused = parser.extractTokens(pdf, "wrong", "locked.pdf")
            assertIs<InvalidPasswordException>(refused.exceptionOrNull(), "a wrong password must be reported as a wrong password")
        }

    @Test
    fun `a PDF locked with RC4 128 opens only with its password`() = assertOpensOnlyWithItsPassword(lockedPdf(128, aes = false))

    @Test
    fun `a PDF locked with AES 128 opens only with its password`() = assertOpensOnlyWithItsPassword(lockedPdf(128, aes = true))

    @Test
    fun `a PDF locked with AES 256 opens only with its password`() = assertOpensOnlyWithItsPassword(lockedPdf(256, aes = true))
}
