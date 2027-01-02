package com.payslipmax.pdfparser.ui.representation

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.database.RepresentationDraftEntity
import com.payslipmax.pdfparser.repository.FinancialIntelligenceRepository
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.ui.UI_STOP_TIMEOUT_MS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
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

/** The letters' own view model (docs/Plan/17 P4), without a screen. Every letter here is made up. */
@OptIn(ExperimentalCoroutinesApi::class)
class RepresentationViewModelTest {
    private val main = StandardTestDispatcher()
    private val dao = FakePayslipDao()
    private val newest = RepresentationDraftEntity("newest", "02/2031", "TPTA_ENTITLEMENT", "PCDA_O_PUNE", "Subject B", "Old text B", 2L)
    private val older = RepresentationDraftEntity("older", "01/2031", "TPTA_ENTITLEMENT", "PCDA_O_PUNE", "Subject A", "Old text A", 1L)
    private lateinit var model: RepresentationViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(main)
        runBlocking { listOf(older, newest).forEach { dao.insertRepresentationDraft(it) } }
        model = RepresentationViewModel(FinancialIntelligenceRepository(dao, main), MutableStateFlow(0))
    }

    @AfterTest
    fun tearDown() {
        model.viewModelScope.cancel()
        main.scheduler.runCurrent()
        Dispatchers.resetMain()
    }

    private suspend fun savedLetters() = dao.getAllRepresentationDrafts().first()

    /** What a letters screen does while it is open: collects the list. */
    private fun TestScope.visit() = launch { model.drafts.collect {} }.also { runCurrent() }

    @Test
    fun aSavedLetterIsStoredAsGivenAndTheOthersAreLeftAlone() =
        runTest(main) {
            val edited = newest.copy(bodyText = "New text")
            model.updateDraft(edited)
            runCurrent()

            assertEquals(listOf(edited, older), savedLetters())
        }

    @Test
    fun anOpenScreenSeesASaveAndALetterTheAuditRemoves() =
        runTest(main) {
            val visit = visit()
            assertEquals(listOf(newest, older), model.drafts.value)

            model.updateDraft(older.copy(bodyText = "New text"))
            runCurrent()
            assertEquals(listOf(newest, older.copy(bodyText = "New text")), model.drafts.value)

            dao.deleteRepresentationDraft(newest.id)
            runCurrent()
            assertEquals(listOf(older.copy(bodyText = "New text")), model.drafts.value)
            visit.cancel()
        }

    /** WHY: the letters are not watched while no screen shows them, but the last list is kept, so the next visit does not start empty. */
    @Test
    fun betweenVisitsTheListIsKeptButNoLongerWatched() =
        runTest(main) {
            visit().cancel()
            advanceTimeBy(UI_STOP_TIMEOUT_MS + 1)
            runCurrent()

            dao.deleteRepresentationDraft(older.id)
            runCurrent()
            assertEquals(listOf(newest, older), model.drafts.value, "kept, and not watched")

            val secondVisit = visit()
            assertEquals(listOf(newest), model.drafts.value, "the next visit catches up")
            secondVisit.cancel()
        }
}
