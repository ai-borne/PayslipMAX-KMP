package com.payslipmax.pdfparser.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.database.RepresentationDraftEntity
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.FinancialIntelligenceRepository
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.testing.FakeLetterShare
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.ui.PayslipViewModel
import com.payslipmax.pdfparser.ui.UI_STOP_TIMEOUT_MS
import com.payslipmax.pdfparser.ui.representation.RepresentationViewModel
import com.payslipmax.pdfparser.ui.setPremiumEnabled
import com.payslipmax.pdfparser.ui.testPayslipViewModel
import com.payslipmax.pdfparser.ui.theme.AppStrings
import com.payslipmax.pdfparser.ui.theme.AppStringsPremium
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The letters screen as the officer uses it (docs/Plan/17 P4), run on Android by `RepresentationScreenTest` and on Kotlin/Native by
 * `RepresentationScreenIosTest`: the swipe guard it reports to matters only on the iPhone. System Back is Android's, so it is in
 * `RepresentationBackTest`. Every letter here is made up.
 */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTestApi::class)
abstract class RepresentationScreenContract {
    private val main = StandardTestDispatcher(TestCoroutineScheduler())

    // The database has a clock of its own, which only [settle] runs (Compose's waitForIdle also runs Main's). So a test can hold a save that
    // has started but is not written yet, and can look at the screen before the database has answered.
    private val storage = StandardTestDispatcher(TestCoroutineScheduler())
    private val dao = FakePayslipDao()
    private val slowDao =
        object : PayslipDao by dao {
            override fun getAllRepresentationDrafts() = dao.getAllRepresentationDrafts().flowOn(storage)
        }
    private val letterShare = FakeLetterShare()
    private lateinit var viewModel: PayslipViewModel
    private lateinit var representationViewModel: RepresentationViewModel

    private val newest = letter("newest", "02/2031", createdAt = 2L)
    private val older = letter("older", "01/2031", createdAt = 1L)

    private var mounted by mutableStateOf(true)
    private val guardReports = mutableListOf<Boolean>()
    private var backs = 0

    private fun letter(
        id: String,
        month: String,
        createdAt: Long,
    ) = RepresentationDraftEntity(id, month, "TPTA_ENTITLEMENT", "PCDA_O_PUNE", "Subject $id", "Old text $id", createdAt)

    @BeforeTest
    fun setUpScreen() {
        Dispatchers.setMain(main)
        runBlocking { listOf(newest, older).forEach { dao.insertRepresentationDraft(it) } }
        viewModel = testPayslipViewModel(PayslipRepository(dao, FakePdfParser(), Dispatchers.Unconfined), AppSettingsStore(dao))
        representationViewModel = RepresentationViewModel(FinancialIntelligenceRepository(slowDao, storage), MutableStateFlow(0))
    }

    @AfterTest
    fun tearDownScreen() {
        viewModel.viewModelScope.cancel()
        representationViewModel.viewModelScope.cancel()
        main.scheduler.runCurrent()
        Dispatchers.resetMain()
    }

    private fun savedLetters(): List<RepresentationDraftEntity> = runBlocking { dao.getAllRepresentationDrafts().first() }

    private fun ComposeUiTest.settle() {
        repeat(2) {
            main.scheduler.runCurrent()
            storage.scheduler.runCurrent()
        }
        waitForIdle()
    }

    private fun ComposeUiTest.openScreen() {
        setContent {
            if (mounted) {
                RepresentationScreen(
                    viewModel = viewModel,
                    onBack = { backs++ },
                    onUnsavedStateChanged = { guardReports += it },
                    representationViewModel = representationViewModel,
                    letterShare = letterShare,
                )
            }
        }
        settle()
    }

    /** Opens the newest letter (the first in the list) and types [text] over it. */
    private fun ComposeUiTest.editNewest(text: String) {
        onAllNodesWithText(AppStringsPremium.representationEditBtn)[0].performClick()
        settle()
        onNode(hasSetTextAction()).assertTextContains(newest.bodyText)
        onNode(hasSetTextAction()).performTextReplacement(text)
        settle()
    }

    private fun ComposeUiTest.assertListIsShown() {
        onNodeWithText(AppStringsPremium.representationTitle).assertExists()
        onNode(hasSetTextAction()).assertDoesNotExist()
    }

    @Test
    fun savingAnEditedLetterStoresTheNewTextAndChangesNothingElse() =
        runComposeUiTest {
            openScreen()
            editNewest("New text")
            onNodeWithText(AppStringsPremium.representationSaveBtn).performClick()
            settle()

            assertListIsShown()
            assertEquals(listOf(newest.copy(bodyText = "New text"), older), savedLetters())

            // Opening it again shows the saved text, not the copy the list held before the save.
            onAllNodesWithText(AppStringsPremium.representationEditBtn)[0].performClick()
            settle()
            onNode(hasSetTextAction()).assertTextContains("New text")
        }

    @Test
    fun cancelKeepsTheOldText() =
        runComposeUiTest {
            openScreen()
            editNewest("Thrown away")
            onNodeWithText(AppStrings.btnCancel).performClick()
            settle()

            assertListIsShown()
            assertEquals(listOf(newest, older), savedLetters())
            assertEquals(0, backs, "Cancel closes the letter, not the screen")
        }

    /** WHY: an officer who presses Save and leaves at once must not lose the edit without a word. */
    @Test
    fun aSaveThatHasStartedFinishesWhenTheScreenClosesStraightAfter() =
        runComposeUiTest {
            openScreen()
            editNewest("New text")
            onNodeWithText(AppStringsPremium.representationSaveBtn).performClick()
            waitForIdle()
            main.scheduler.runCurrent()
            assertEquals(listOf(newest, older), savedLetters(), "premise: the save has started and is not written yet")

            mounted = false
            waitForIdle()
            settle()

            assertEquals(listOf(newest.copy(bodyText = "New text"), older), savedLetters())
        }

    @Test
    fun theBackArrowOnTheListLeavesTheScreen() =
        runComposeUiTest {
            openScreen()
            onNodeWithContentDescription(AppStrings.btnBack).performClick()
            settle()

            assertEquals(1, backs)
        }

    /**
     * WHY: the empty message tells an officer that no discrepancy was found. On a second visit the letters are there from the first
     * frame, before the database has answered, so that message must not appear in between.
     */
    @Test
    fun aSecondVisitShowsTheLettersAtOnceAndNeverTheEmptyMessage() =
        runComposeUiTest {
            openScreen()
            onNodeWithText(newest.subject).assertExists()

            mounted = false
            waitForIdle()
            settle()
            // On both clocks: the list's own timeout runs on the database's.
            listOf(main, storage).forEach { it.scheduler.advanceTimeBy(UI_STOP_TIMEOUT_MS + 1) }
            settle() // Nothing of the first visit is left running, so the list is only remembered.

            mounted = true
            waitForIdle() // No settle(): the database has not answered this visit yet.

            onNodeWithText(newest.subject).assertExists()
            onNodeWithText(older.subject).assertExists()
            onNodeWithText(AppStringsPremium.representationDraftsEmpty).assertDoesNotExist()
        }

    /** WHY (docs/Plan/17 P10): a full phone or a missing share sheet closed the app on Android and did nothing on the iPhone. */
    @Test
    fun aLetterThatCannotBeSharedSaysSoUntilOneCan() =
        runComposeUiTest {
            openScreen()
            viewModel.setPremiumEnabled(true) // a debug build has it anyway, a release build does not
            settle()
            letterShare.isBroken = true
            onAllNodesWithText(AppStringsPremium.representationExportPdfBtn)[0].performClick()
            settle()
            onNodeWithText(AppStringsPremium.representationShareFailed).assertExists()

            letterShare.isBroken = false
            onAllNodesWithText(AppStringsPremium.representationExportPdfBtn)[0].performClick()
            settle()

            onNodeWithText(AppStringsPremium.representationShareFailed).assertDoesNotExist()
            assertEquals(listOf(newest.disputeMonth), letterShare.shared)
        }

    // The swipe guard: iOS blocks the edge swipe while the last report is true (IosNavHost.hasActiveUnsavedSubState).

    @Test
    fun anOpenLetterBlocksTheSwipeUntilItIsSaved() =
        runComposeUiTest {
            openScreen()
            assertEquals(listOf(false), guardReports, "the list alone blocks nothing")
            editNewest("New text")
            assertEquals(listOf(false, true), guardReports)

            onNodeWithText(AppStringsPremium.representationSaveBtn).performClick()
            settle()

            assertEquals(listOf(false, true, false), guardReports)
        }

    @Test
    fun anOpenLetterBlocksTheSwipeUntilItIsCancelled() =
        runComposeUiTest {
            openScreen()
            editNewest("New text")
            assertEquals(listOf(false, true), guardReports)

            onNodeWithText(AppStrings.btnCancel).performClick()
            settle()

            assertEquals(listOf(false, true, false), guardReports)
        }
}
