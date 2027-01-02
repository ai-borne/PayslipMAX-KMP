package com.payslipmax.pdfparser

import android.content.Intent
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.content.FileProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.payslipmax.pdfparser.database.PayslipPdfEntity
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.parser.PdfParser
import com.payslipmax.pdfparser.repository.BACKUP_EXPORT_FILE_NAME
import com.payslipmax.pdfparser.repository.CARD_IMAGE_SHARE_FILE_NAME
import com.payslipmax.pdfparser.repository.PAGE_SHARE_FILE_NAME
import com.payslipmax.pdfparser.testing.HeldPdfParser
import com.payslipmax.pdfparser.testing.SyntheticMonths
import com.payslipmax.pdfparser.ui.screens.ReparsePasswordFieldTestTag
import com.payslipmax.pdfparser.ui.theme.AppStrings
import com.payslipmax.pdfparser.ui.theme.DataToolsStrings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Wipe, re-parse and View Original in the real app, with a real rebuild of the activity (docs/Plan/17 P10). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DataToolsInTheAppTest : RealAppHarness() {
    private val app get() = ApplicationProvider.getApplicationContext<PayslipApplication>()
    private val parser = HeldPdfParser()
    private val stored = SyntheticMonths.payslip(2024, 8, dsopBalance = 1_000_000.0)

    private fun launchWithAPayslip() {
        loadKoinModules(module { single<PdfParser> { parser } })
        runBlocking {
            dao.insertPayslip(stored.toEncryptedEntity())
            dao.insertPayslipPdf(PayslipPdfEntity(stored.dateStr, PDF))
        }
        launch()
    }

    private fun openRow(text: String) {
        tap(AppStrings.navigationSettings)
        waitFor(text)
        composeRule.onNode(hasText(text)).performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun aWipeWithAPinSetTakesThePayslipsAndThePinAndTheNextStartAsksForNone() {
        setPin()
        launchWithAPayslip()
        typePin()

        openRow(DataToolsStrings.wipeRow)
        press(DataToolsStrings.wipeButton)
        waitFor(DataToolsStrings.wipeDone)

        runBlocking {
            assertEquals(emptyList(), dao.getAllPayslips().first())
            assertEquals(false to "", dao.getSettings()?.let { it.isLockEnabled to it.appPinHash })
        }
        press(DataToolsStrings.wipeDoneButton)
        activity.close()
        launch()
        waitFor(AppStrings.dashboardEmptyStateTitle)
        assertFalse(isShown(AppStrings.lockScreenTitle))
    }

    @Test
    fun aDarkModeSwitchDuringAReparseKeepsTheDialogAndItsResult() {
        parser.parser.result = Result.success(stored)
        launchWithAPayslip()
        openRow(DataToolsStrings.reparseRow)
        composeRule.onNodeWithTag(ReparsePasswordFieldTestTag).performTextInput("pw")
        press(DataToolsStrings.reparseButton)

        activity.recreate()
        waitFor(DataToolsStrings.reparseBody)
        parser.release()

        waitFor("${DataToolsStrings.reparseSuccessPrefix}1/1")
    }

    private fun viewOriginal(name: String): File {
        // FileProvider remembers the cache folder for the whole JVM, and every test has a folder of its own.
        (FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as MutableMap<*, *>).clear()
        activity.onActivity {
            MainActivity::class.java.getDeclaredMethod("openPdf", ByteArray::class.java, String::class.java).apply { isAccessible = true }.invoke(it, PDF, name)
        }
        val chooser = assertNotNull(shadowOf(app).nextStartedActivity, "the viewer was asked for")

        @Suppress("DEPRECATION")
        val uri = assertNotNull(chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)?.data)
        return File(app.cacheDir, assertNotNull(uri.path).substringAfter("/pdf_cache/"))
    }

    /** WHY: after a re-parse a payslip is called "08/2024.pdf", and View Original did nothing; "../" in a restored backup's name left the cache. */
    @Test
    fun viewOriginalOpensACopyInsideTheCacheWhateverThePayslipIsCalled() {
        launchWithAPayslip()

        listOf("08/2024.pdf", "../escaped.pdf", "../databases/payslips.db").forEach { name ->
            val copy = viewOriginal(name)
            assertTrue(copy.canonicalPath.startsWith(app.cacheDir.canonicalPath + "/"))
            assertTrue(copy.readBytes().contentEquals(PDF))
        }

        assertFalse(File(app.cacheDir.parentFile, "escaped.pdf").exists() || File(app.cacheDir.parentFile, "databases/payslips.db").exists())
    }

    /** WHY: the viewer reads the copy while our activity may be rebuilt behind it; only a new process may take it away. */
    @Test
    fun aRebuiltActivityKeepsTheOpenedCopyAndAFreshStartDeletesIt() {
        launchWithAPayslip()
        val copy = viewOriginal("payslip.pdf")

        activity.recreate()
        activity.close()
        activity = ActivityScenario.launch(MainActivity::class.java)
        assertTrue(copy.exists(), "the same process: a viewer may be reading it")

        app.onCreate() // what a new process runs first
        assertFalse(copy.exists())
    }

    /** WHY: a kind that is missing from the app's list survives both a fresh start and a wipe, and nothing else would show it. */
    @Test
    fun aFreshStartDeletesEveryKindOfPrivateCopy() {
        launchWithAPayslip()
        val copies =
            listOf(
                BACKUP_EXPORT_FILE_NAME,
                "PayslipMax-restore.pcda",
                PAGE_SHARE_FILE_NAME,
                CARD_IMAGE_SHARE_FILE_NAME,
                "shared-letters/letter.pdf",
                "opened-pdfs/one/payslip.pdf",
                "mlkit_docscan_ui_client/page.jpg",
                "left by 1.6.5.pdf",
            ).map { File(app.cacheDir, it) }
        copies.forEach {
            it.parentFile?.mkdirs()
            it.writeBytes(PDF)
        }

        app.onCreate()

        assertEquals(emptyList(), copies.filter { it.exists() }.map { it.name })
    }

    private companion object {
        val PDF = byteArrayOf(0x25, 0x50, 0x44, 0x46)
    }
}
