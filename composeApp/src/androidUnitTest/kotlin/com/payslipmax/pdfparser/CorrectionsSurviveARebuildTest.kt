package com.payslipmax.pdfparser

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import com.payslipmax.pdfparser.crypto.CryptoHelper
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.database.toCorrectionList
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.di.correctionModule
import com.payslipmax.pdfparser.di.modelDownloadModule
import com.payslipmax.pdfparser.di.payslipStoreModule
import com.payslipmax.pdfparser.insights.gemma.GemmaBaseModelInstaller
import com.payslipmax.pdfparser.parser.PdfParser
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.FinancialIntelligenceRepository
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.testing.FakeGemmaBaseModelInstaller
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.SyntheticMonths
import com.payslipmax.pdfparser.testing.preferencesTestModule
import com.payslipmax.pdfparser.testing.testAppModule
import com.payslipmax.pdfparser.ui.settings.testPreferences
import com.payslipmax.pdfparser.ui.theme.AppStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.koin.core.context.loadKoinModules
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * WHY (owner, 2027-01-01): a phone that turns dark at sunset builds the whole activity anew, and that used to throw away what the officer was
 * typing. The real [MainActivity] over the real Koin graph, really rebuilt; only the database, the PDF engine and the model store are made up.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CorrectionsSurviveARebuildTest {
    // Empty: the activity is launched by the test, after its fakes are in Koin.
    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val dao = FakePayslipDao()
    private lateinit var activity: ActivityScenario<MainActivity>

    @BeforeTest
    fun setUp() {
        runBlocking { dao.insertPayslip(SyntheticMonths.payslip(2024, 8, dsopBalance = 1_000_000.0).toEncryptedEntity()) }
        loadKoinModules(
            listOf(
                testAppModule(),
                modelDownloadModule(),
                payslipStoreModule(),
                correctionModule(),
                preferencesTestModule { testPreferences(dao) },
                module {
                    single<PayslipDao> { dao }
                    single<PdfParser> { FakePdfParser() }
                    single { PayslipRepository(get(), get(), Dispatchers.Unconfined) }
                    single { FinancialIntelligenceRepository(get(), Dispatchers.Unconfined) }
                    single { AppSettingsStore(get()) }
                    single<GemmaBaseModelInstaller> { FakeGemmaBaseModelInstaller() }
                },
            ),
        )
    }

    @AfterTest
    fun tearDown() {
        activity.close()
        stopKoin()
    }

    private fun isShown(text: String) = composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    /** The payslips are decrypted on a real background thread, so the screen is waited for, not assumed. */
    private fun waitFor(text: String) = composeRule.waitUntil(WAIT_MS) { isShown(text) }

    private fun tap(text: String) {
        waitFor(text)
        composeRule.onAllNodesWithText(text).onFirst().performClick()
        composeRule.waitForIdle()
    }

    /** Not by position: on this small screen the card with Apply lies over the lines, and the last keys of the PIN pad are outside it. */
    private fun press(text: String) {
        composeRule.onNode(hasText(text) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
    }

    private fun typePin() {
        waitFor(AppStrings.lockScreenTitle)
        PIN.forEach { press(it.toString()) }
    }

    private fun startEditing() {
        tap(AppStrings.navigationHistory)
        composeRule.waitUntil(WAIT_MS) { composeRule.onAllNodes(hasScrollToIndexAction()).fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("August"))
        tap("August")
        waitFor(AppStrings.replicaEditLabel)
        composeRule.onNodeWithText(AppStrings.replicaEditLabel).performScrollTo().performClick()
        waitFor(AppStrings.correctionSessionApply)
        press("BPAY")
        composeRule.onNodeWithText(AppStrings.correctionDialogAmountLabel).performTextReplacement("160000")
        tap(AppStrings.correctionSave)
        assertTrue(isShown(ONE_EDIT), "premise: one edit, not stored yet")
    }

    private fun pressBack() {
        activity.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
    }

    private fun stored() = runBlocking { dao.getCorrectionByDate("08/2024")?.toCorrectionList()?.single()?.amount }

    @Test
    fun withoutAPinTheEditsAreThereAfterADarkModeSwitchAndCanBeApplied() {
        activity = ActivityScenario.launch(MainActivity::class.java)
        startEditing()

        activity.recreate()
        waitFor(ONE_EDIT)
        assertNull(stored(), "a rebuild stores nothing by itself")

        tap(AppStrings.correctionSessionApply)
        composeRule.waitUntil(WAIT_MS) { !isShown(AppStrings.correctionSessionApply) }
        assertEquals(160_000.0, stored())
        assertTrue(isShown(AppStrings.explorerHeader), "the payslip page stays")
    }

    /** WHY: the edits are pay figures. Behind the PIN they wait, and nothing of them or of the payslip may be drawn. */
    @Test
    fun withAPinTheEditsWaitUnseenBehindTheLock() {
        runBlocking { dao.insertSettings(AppSettingsEntity(isLockEnabled = true, appPinHash = CryptoHelper.sha256(PIN))) }
        activity = ActivityScenario.launch(MainActivity::class.java)
        typePin()
        startEditing()

        activity.recreate()
        waitFor(AppStrings.lockScreenTitle)
        assertFalse(isShown(ONE_EDIT) || isShown(AppStrings.explorerHeader) || isShown("BPAY"))

        typePin()
        waitFor(ONE_EDIT)
    }

    @Test
    fun backAfterTheSwitchEndsEditingFirstAndOnlyThenLeaves() {
        activity = ActivityScenario.launch(MainActivity::class.java)
        startEditing()
        activity.recreate()
        waitFor(ONE_EDIT)

        pressBack()
        assertFalse(isShown(AppStrings.correctionSessionApply))
        assertTrue(isShown(AppStrings.explorerHeader), "the first Back only ends editing")

        pressBack()
        assertFalse(isShown(AppStrings.explorerHeader))
        assertNull(stored())
    }

    /** WHY: edits live as long as the page is open. An app opened afresh has no page open, so they must not wait for the next payslip. */
    @Test
    fun anAppOpenedAfreshHasNoEdits() {
        activity = ActivityScenario.launch(MainActivity::class.java)
        startEditing()
        activity.close()

        activity = ActivityScenario.launch(MainActivity::class.java)
        tap(AppStrings.navigationHistory)
        composeRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("August"))
        tap("August")

        waitFor(AppStrings.replicaEditLabel)
        assertFalse(isShown(AppStrings.correctionSessionApply))
        assertNull(stored())
    }

    private companion object {
        const val PIN = "2580"
        const val WAIT_MS = 10_000L
        val ONE_EDIT = "${AppStrings.correctionSessionActivePrefix} (1)"
    }
}
