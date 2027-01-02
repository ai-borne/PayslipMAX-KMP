package com.payslipmax.pdfparser.ui.screens.guide.part2.bank

import com.payslipmax.pdfparser.guide.model.Part2Lookup
import com.payslipmax.pdfparser.guide.preclaim.CalendarDate
import com.payslipmax.pdfparser.part2.data.InMemoryLastBackupStorage
import com.payslipmax.pdfparser.part2.domain.EntryForm
import com.payslipmax.pdfparser.part2.domain.Part2LookupIndex
import com.payslipmax.pdfparser.part2.pages.PageStore
import com.payslipmax.pdfparser.part2.space.FreeSpaceGate
import com.payslipmax.pdfparser.repository.StoredDataGate
import com.payslipmax.pdfparser.testing.FakeFreeSpaceReader
import com.payslipmax.pdfparser.testing.FakePageEncoder
import com.payslipmax.pdfparser.testing.FakePart2Repository
import com.payslipmax.pdfparser.testing.SyntheticGuidePart2
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher

/** The Bank's view models over the in-memory repository and the synthetic Part II lookup, with a fixed day and clock so ages are exact. */
@OptIn(ExperimentalCoroutinesApi::class)
open class BankTestBase(lookup: Part2Lookup = SyntheticGuidePart2.lookup) {
    val repository = FakePart2Repository()
    val space = FakeFreeSpaceReader()
    val lastBackup = InMemoryLastBackupStorage()
    val gate = StoredDataGate()

    /** Counted up by a test that wipes: the Bank hears only that it happened. */
    val wipes = MutableStateFlow(0)
    val dispatcher: CoroutineDispatcher = UnconfinedTestDispatcher()
    val today = CalendarDate(2026, 10, 30)
    var now = 1_000_000L
    private var ids = 0
    private val index = Part2LookupIndex(lookup)

    fun bank(): BankViewModel =
        BankViewModel(
            repository = repository,
            formFor = { EntryForm.of(index, it) },
            nameOf = { index.code(it)?.name },
            lastBackup = lastBackup,
            pageStore = PageStore(FakePageEncoder(), repository, dispatcher, FreeSpaceGate(space)),
            gate = gate,
            wipes = wipes,
            today = { today },
            clock = { now },
            newId = { "new-${++ids}" },
            dispatcher = dispatcher,
        )
}
