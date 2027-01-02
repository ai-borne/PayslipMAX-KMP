package com.payslipmax.pdfparser.ui

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.database.LedgerRecordEntity
import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.database.RepresentationDraftEntity
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.FinancialIntelligenceRepository
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.testing.FakeCrashReporter
import com.payslipmax.pdfparser.testing.FakeGuideNotesRepository
import com.payslipmax.pdfparser.testing.FakeGuideRepository
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.SyntheticLeaveAccumulation
import com.payslipmax.pdfparser.testing.SyntheticMonths
import com.payslipmax.pdfparser.ui.datatools.TestDataTools
import com.payslipmax.pdfparser.ui.representation.RepresentationViewModel
import com.payslipmax.pdfparser.ui.screens.guide.GuideNotesViewModel
import com.payslipmax.pdfparser.ui.screens.guide.GuideSearchState
import com.payslipmax.pdfparser.ui.screens.guide.GuideSearchViewModel
import com.payslipmax.pdfparser.ui.screens.guide.GuideViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/**
 * WHY (docs/Plan/17 P10): these keep their last answer between visits, so a wiped letter or note stayed in memory and was the first thing the next
 * visit drew. Each drops its own when it hears of a wipe. The Orders Bank is in `BankWipeTest`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class WipedDataLeavesMemoryTest {
    private val main = StandardTestDispatcher()
    private val wipes = MutableStateFlow(0)
    private val dao = FakePayslipDao()
    private val letter = RepresentationDraftEntity("x", "02/2031", "TPTA_ENTITLEMENT", "PCDA_O_PUNE", "Subject", "Body", 2L)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(main)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    /** A screen that shows [state] until it is closed, and the last thing it showed is still held [afterMillis] later. */
    private suspend fun TestScope.visit(
        state: StateFlow<*>,
        afterMillis: Long,
    ) {
        val empty = state.value
        val visit = launch { state.collect {} }
        runCurrent()
        assertNotEquals(empty, state.value, "premise: the visit filled it")
        visit.cancel()
        advanceTimeBy(afterMillis)
        runCurrent()
        assertNotEquals(empty, state.value, "premise: it is still held")
    }

    private suspend fun TestScope.wipe() {
        dao.clearAllUserData()
        wipes.value++
        runCurrent()
    }

    private val longAfter = UI_STOP_TIMEOUT_MS * 2
    private val soonAfter = UI_STOP_TIMEOUT_MS / 2

    private fun lettersAreGone(afterMillis: Long) =
        runTest(main) {
            dao.insertRepresentationDraft(letter)
            val letters = RepresentationViewModel(FinancialIntelligenceRepository(dao, main), wipes)
            visit(letters.drafts, afterMillis)

            wipe()

            assertEquals(emptyList(), letters.drafts.value)
            letters.viewModelScope.cancel()
        }

    @Test
    fun theLettersAreGoneLongAfterAVisit() = lettersAreGone(longAfter)

    @Test
    fun theLettersAreGoneSoonAfterAVisitWhenTheDatabaseIsStillWatched() = lettersAreGone(soonAfter)

    /** WHY: resetting a list that is on screen must not also stop it, or the next import's letters would not appear. */
    @Test
    fun aListOnScreenIsEmptiedAndThenFollowsTheNextChange() =
        runTest(main) {
            dao.insertRepresentationDraft(letter)
            val letters = RepresentationViewModel(FinancialIntelligenceRepository(dao, main), wipes)
            backgroundScope.launch { letters.drafts.collect {} }
            runCurrent()

            wipe()
            assertEquals(emptyList(), letters.drafts.value)

            dao.insertRepresentationDraft(letter.copy(id = "next"))
            runCurrent()
            assertEquals(listOf("next"), letters.drafts.value.map { it.id })
            letters.viewModelScope.cancel()
        }

    /** WHY: shown again before the slow database has answered, the screen must not draw the wiped letter first. */
    @Test
    fun theNextVisitNeverShowsAWipedLetterFirst() =
        runTest(main) {
            dao.insertRepresentationDraft(letter)
            val letters = RepresentationViewModel(FinancialIntelligenceRepository(dao, main), wipes)
            visit(letters.drafts, longAfter)
            wipe()

            val seen = mutableListOf<List<String>>()
            backgroundScope.launch { letters.drafts.collect { seen += it.map(RepresentationDraftEntity::id) } }
            runCurrent()

            assertEquals(listOf(emptyList()), seen.distinct())
            letters.viewModelScope.cancel()
        }

    private fun theGuideForgets(afterMillis: Long) =
        runTest(main) {
            val store = FakeGuideNotesRepository(clock = { 1L })
            store.save("RB-T5", "Ask about the zebra form", "rev")
            val guide = GuideViewModel(FakeGuideRepository(), FakeCrashReporter(), main)
            guide.load()
            val notes = GuideNotesViewModel(store, guide, main, wipes)
            val search = GuideSearchViewModel(guide, main, notes, wipes)
            search.setUnlocked(true)
            search.onQueryChange("zebra")
            visit(notes.state, afterMillis)
            visit(search.state, afterMillis)

            store.delete("RB-T5")
            wipe()

            assertEquals(emptySet(), notes.state.value.notedCards)
            assertEquals(GuideSearchState.Idle, search.state.value, "its rows said which card the note is on")
        }

    @Test
    fun theGuideNotesAndWhatSearchFoundInThemAreGoneLongAfterAVisit() = theGuideForgets(longAfter)

    @Test
    fun theGuideNotesAndWhatSearchFoundInThemAreGoneSoonAfterAVisit() = theGuideForgets(soonAfter)

    @Test
    fun theLedgerAndTheLeaveBankAreGone() =
        runTest(main) {
            val leave = SyntheticLeaveAccumulation.table(SyntheticLeaveAccumulation.BELOW_CAP_DAYS)
            val december = SyntheticMonths.payslip(2024, 12, dsopBalance = 1_000_000.0).copy(leaveAccumulation = leave)
            dao.insertPayslip(december.toEncryptedEntity())
            FinancialIntelligenceRepository(dao, main).processPayslipAndRunAnalysis(december)
            var isAnswering = true
            val slow =
                object : PayslipDao by dao {
                    override fun getAllLedgerRecords(): Flow<List<LedgerRecordEntity>> =
                        flow {
                            if (!isAnswering) MutableStateFlow(false).first { it }
                            emitAll(dao.getAllLedgerRecords())
                        }
                }
            val repository = PayslipRepository(dao, FakePdfParser(), main)
            val tools = TestDataTools(repository, AppSettingsStore(dao))
            val viewModel = testPayslipViewModel(repository, AppSettingsStore(dao), FinancialIntelligenceRepository(slow, main), dataTools = tools)
            runCurrent()
            visit(viewModel.ledgerRecords, longAfter)
            visit(viewModel.leaveBankSummary, longAfter)

            isAnswering = false
            tools.wiper.wipe()
            runCurrent()

            assertNull(viewModel.ledgerRecords.value, "not read again yet, and not the wiped one")
            assertNull(viewModel.leaveBankSummary.value)
            viewModel.viewModelScope.cancel()
        }
}
