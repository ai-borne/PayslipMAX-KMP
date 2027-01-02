package com.payslipmax.pdfparser.ui.screens.guide.part2.bank

import com.payslipmax.pdfparser.part2.pages.PageScan
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.DataWiper
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.repository.PrivateCopies
import com.payslipmax.pdfparser.repository.WipeResult
import com.payslipmax.pdfparser.testing.FakePageScanner
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.FakeScannedPage
import com.payslipmax.pdfparser.testing.SyntheticBank
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** WHY (docs/Plan/17 P10): the Bank kept its list and its open form through a wipe, and Save on that form stored a wiped entry again. */
class BankWipeTest : BankTestBase() {
    private suspend fun wipe() {
        repository.deleteEntry(ENTRY)
        wipes.value++
    }

    @Test
    fun theListTheFormAndWhatWasPendingAreGone() =
        runTest(dispatcher) {
            repository.saveEntry(SyntheticBank.entry(ENTRY, code = CODE))
            val bank = bank()
            val visit = launch { bank.state.collect {} }
            assertEquals(1, bank.state.first { it.loaded }.view.all)
            visit.cancel()
            assertNotNull(bank.openEditor(ENTRY))
            val order = bank.orderModel("order")
            val begun = assertNotNull(bank.beginNew(CODE))
            bank.revealEntry(ENTRY)

            wipe()

            assertEquals(0, bank.state.value.view.all)
            assertNull(bank.openEditor(ENTRY), "nothing is left to edit")
            assertFalse(bank.isPending(begun))
            assertNull(bank.reveal.value)
            assertTrue(bank.orderModel("order") !== order, "the order that was open is let go")
        }

    @Test
    fun aFormThatWasOpenCannotStoreTheWipedEntryAgain() =
        runTest(dispatcher) {
            repository.saveEntry(SyntheticBank.entry(ENTRY, code = CODE))
            val form = assertNotNull(bank().openEditor(ENTRY))

            wipe()
            var outcome: SaveOutcome? = null
            SyntheticBank.entry(ENTRY, code = CODE).let { complete ->
                form.setFrom(complete.from)
                form.setTo(complete.to)
                complete.data.forEachIndexed(form::setData)
            }
            assertEquals(emptyMap(), form.form.check(form.state.value.input), "premise: only its being closed can stop it")
            form.save { outcome = it }

            assertNull(repository.entry(ENTRY))
            assertTrue(outcome != SaveOutcome.SAVED)
        }

    /** WHY: saving a scan encodes its pages one by one, which takes seconds; wiped in between, the rest of the order would be stored afterwards. */
    @Test
    fun aWipeIsRefusedWhileAScannedOrderIsBeingSaved() =
        runTest(dispatcher) {
            repository.saveEntry(SyntheticBank.entry(ENTRY, code = CODE))
            val dao = FakePayslipDao()
            val wiper = DataWiper(PayslipRepository(dao, FakePdfParser(), Dispatchers.Unconfined), AppSettingsStore(dao), PrivateCopies(emptyList()), gate, {}, Dispatchers.Unconfined)
            var answer: WipeResult? = null
            val attach = bank().attach
            attach.begin(ENTRY)
            attach.scan(FakePageScanner().apply { next = PageScan.Pages(listOf(FakeScannedPage(byteArrayOf(1, 2, 3), name = "a"))) })
            repository.onSaveOrder = { answer = wiper.wipe() }

            attach.save {}

            assertEquals(WipeResult.BUSY, answer)
            assertEquals(WipeResult.DONE, wiper.wipe())
        }

    private companion object {
        const val ENTRY = "stored"
        const val CODE = "SECONDCODE"
    }
}
