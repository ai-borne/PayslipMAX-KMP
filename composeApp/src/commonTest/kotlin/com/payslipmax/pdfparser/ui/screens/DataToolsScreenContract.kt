package com.payslipmax.pdfparser.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.database.PayslipPdfEntity
import com.payslipmax.pdfparser.testing.FakeCrashReporter
import com.payslipmax.pdfparser.testing.FakeGuideRepository
import com.payslipmax.pdfparser.testing.SyntheticMonths
import com.payslipmax.pdfparser.ui.screens.guide.EmptyGuideFormsAtAWipe
import com.payslipmax.pdfparser.ui.screens.guide.GuideNavState
import com.payslipmax.pdfparser.ui.screens.guide.GuideViewModel
import com.payslipmax.pdfparser.ui.screens.guide.part2.Part2LookupViewModel
import com.payslipmax.pdfparser.ui.theme.AppStrings
import com.payslipmax.pdfparser.ui.theme.DataToolsStrings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * WHY (docs/Plan/17 P10, bug B7): a wipe that failed showed nothing at all, and a re-parse that failed showed the exception's own text, which can
 * carry a path or a figure. Both dialogs also forgot what they were doing when their screen was built anew. Run on Android and on Kotlin/Native.
 */
@OptIn(ExperimentalTestApi::class)
abstract class DataToolsScreenContract : MonthScreenHarness() {
    private val stored = SyntheticMonths.payslip(2024, 8, dsopBalance = 2_200_000.0)
    private val leaky = IllegalStateException(LEAK)
    private var isOpen by mutableStateOf(true)

    private fun ComposeUiTest.openSettings() {
        runBlocking {
            dao.insertSettings(AppSettingsEntity(isLockEnabled = true, appPinHash = "made-up-hash"))
            dao.insertPayslipPdf(PayslipPdfEntity(stored.dateStr, byteArrayOf(1)))
        }
        startAppWith(stored)
        openScreen { if (isOpen) DataManagementSection(viewModel, onUpgradePrompt = {}, onPickBackup = {}) }
    }

    /** As the app lock or a dark-mode switch does: the screen goes and a new one comes. */
    private fun ComposeUiTest.openSettingsAnew() {
        isOpen = false
        waitForIdle()
        isOpen = true
        waitForIdle()
    }

    private fun ComposeUiTest.press(text: String) {
        onNodeWithText(text).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.wipe() {
        press(DataToolsStrings.wipeRow)
        press(DataToolsStrings.wipeButton)
    }

    private fun ComposeUiTest.assertSaysOnly(line: String) {
        assertTrue(isShown(line))
        assertFalse(onNodeIsShownWithPart(LEAK))
    }

    private fun ComposeUiTest.onNodeIsShownWithPart(part: String) =
        onAllNodes(androidx.compose.ui.test.hasText(part, substring = true)).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun theWipeAsksFirstAndSaysWhatGoesAndWhatStays() =
        runComposeUiTest {
            openSettings()
            press(DataToolsStrings.wipeRow)

            assertTrue(isShown(DataToolsStrings.wipeTitle) && isShown(DataToolsStrings.wipeKept) && isShown(DataToolsStrings.wipeNoWayBack))
            DataToolsStrings.wipeDeleted.forEach { assertTrue(isShown("• $it")) }
            press(AppStrings.btnCancel)

            assertFalse(isShown(DataToolsStrings.wipeTitle))
            assertEquals(listOf(stored), viewModel.storedPayslips.value.payslips)
        }

    @Test
    fun aWipeThatWorkedSaysSoUntilTheOfficerPressesDone() =
        runComposeUiTest {
            openSettings()
            wipe()

            assertTrue(isShown(DataToolsStrings.wipeDone) && !isShown(DataToolsStrings.wipeButton) && !isShown(AppStrings.btnCancel))
            openSettingsAnew()
            assertTrue(isShown(DataToolsStrings.wipeDone), "the result waits for the officer")
            press(DataToolsStrings.wipeDoneButton)
            assertFalse(isShown(DataToolsStrings.wipeDone))
        }

    @Test
    fun aWipeThatFailedSaysSoAndCanBeTriedAgain() =
        runComposeUiTest {
            openSettings()
            dao.failClearAllWith = leaky
            wipe()
            assertSaysOnly(DataToolsStrings.wipeNothingDeleted)

            dao.failClearAllWith = null
            press(DataToolsStrings.wipeButton)
            assertTrue(isShown(DataToolsStrings.wipeDone))
        }

    @Test
    fun aPinThatStaysOnIsSaidAndCanBeTriedAgain() =
        runComposeUiTest {
            openSettings()
            dao.failInsertSettingsWhen = { true }
            wipe()
            assertTrue(isShown(DataToolsStrings.wipePinKept))

            dao.failInsertSettingsWhen = { false }
            press(DataToolsStrings.wipeButton)
            assertTrue(isShown(DataToolsStrings.wipeDone))
        }

    @Test
    fun aWipeDuringAnotherJobSaysThatNothingWasDeleted() =
        runComposeUiTest {
            openSettings()
            val end = CompletableDeferred<Unit>()
            CoroutineScope(Dispatchers.Unconfined).launch { tools.gate.job { end.await() } }
            wipe()
            end.complete(Unit)

            assertTrue(isShown(DataToolsStrings.wipeBusy))
            press(AppStrings.btnCancel)
            assertEquals(listOf(stored), viewModel.storedPayslips.value.payslips)
        }

    /** WHY: the Guide is a tab away, so nothing on the Settings screen would show that its search text or a half-typed entry was still there. */
    @Test
    fun aWipeDropsWhatWasTypedInTheGuideAndNotSaved() =
        runComposeUiTest {
            startAppWith(stored)
            val search = Part2LookupViewModel(GuideViewModel(FakeGuideRepository(), FakeCrashReporter(), Dispatchers.Unconfined))
            val guide = GuideNavState().also { it.part2Lookup = search }
            search.onQueryChange("variant")
            openScreen { EmptyGuideFormsAtAWipe(guide, tools.wiper) }
            assertEquals("variant", search.query.value)

            runBlocking { tools.wiper.wipe() }
            waitForIdle()

            assertEquals("", search.query.value)
        }

    private fun ComposeUiTest.reparse() {
        press(DataToolsStrings.reparseRow)
        onNodeWithTag(ReparsePasswordFieldTestTag).performTextInput("pw")
        press(DataToolsStrings.reparseButton)
    }

    @Test
    fun aReparseThatFailedShowsOneFixedLine() =
        runComposeUiTest {
            openSettings()
            dao.failGetAllPdfsWith = leaky
            reparse()

            assertSaysOnly(DataToolsStrings.reparseFailed)
        }

    /** A wrong password is not a failed re-parse: every payslip is kept as it was, and named. */
    @Test
    fun aWrongPasswordLosesNothingAndSaysWhichMonthsWereNotRead() =
        runComposeUiTest {
            openSettings()
            parser.result = Result.failure(Exception("PASSWORD_PROTECTED"))
            reparse()

            assertTrue(isShown("${DataToolsStrings.reparseSuccessPrefix}0/1 — ${DataToolsStrings.reparseFailedSuffix}08/2024"))
            assertEquals(listOf(stored), viewModel.storedPayslips.value.payslips)
        }

    @Test
    fun theReparseResultIsThereWhenSettingsIsOpenedAnewAndTheTypedPasswordIsNot() =
        runComposeUiTest {
            openSettings()
            parser.result = Result.success(stored)
            reparse()
            assertEquals("", passwordField(), "dropped as soon as it was used")

            openSettingsAnew()

            assertTrue(isShown("${DataToolsStrings.reparseSuccessPrefix}1/1"))
            assertEquals("", passwordField())
            press(AppStrings.btnCancel)
            assertFalse(isShown(DataToolsStrings.reparseBody))
            assertFalse(isShown("${DataToolsStrings.reparseSuccessPrefix}1/1"))
        }

    /** The field draws bullets; its length gives a kept password away all the same. */
    private fun ComposeUiTest.passwordField() =
        onNodeWithTag(ReparsePasswordFieldTestTag).fetchSemanticsNode().config[SemanticsProperties.EditableText].text

    private companion object {
        const val LEAK = "/data/made/up ABCDE1234F"
    }
}
