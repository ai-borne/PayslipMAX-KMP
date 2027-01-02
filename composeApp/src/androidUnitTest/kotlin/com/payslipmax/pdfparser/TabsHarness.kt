package com.payslipmax.pdfparser

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.repository.FinancialIntelligenceRepository
import com.payslipmax.pdfparser.testing.SyntheticMonths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlin.test.BeforeTest

/** The real app over ten made-up months, with what a test needs to move through its tabs and to read how far one is scrolled. */
abstract class TabsHarness : RealAppHarness() {
    /** With the ledger, as on a phone, where each import writes its row. Without it the app would repair it after the launch, and the card would come late. */
    @BeforeTest
    fun storePayslips() =
        runBlocking {
            val newestYear = (1..8).map { 2024 to it } // long enough that no place is changed by the end of the list
            val payslips =
                (listOf(2022 to 3, 2023 to 5) + newestYear).map { (year, month) ->
                    SyntheticMonths.payslip(year, month, dsopBalance = 1_000_000.0 + year * 100 + month)
                }
            payslips.forEach { dao.insertPayslip(it.toEncryptedEntity()) }
            FinancialIntelligenceRepository(dao, Dispatchers.Unconfined).rebuildAuditHistory(payslips)
        }

    /** Waits for the page: the payslips come from a real background thread, and GitHub's machine was once slower than any fixed wait. */
    private fun scrolling(): SemanticsNodeInteraction {
        val pages = composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        composeRule.waitUntil(WAIT_MS) { pages.fetchSemanticsNodes().isNotEmpty() }
        return pages.onFirst()
    }

    /** A list reports 500 for each item above the first one on screen, plus how far that one is scrolled. */
    protected fun place() = scrolling().fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

    protected fun settle() {
        composeRule.waitForIdle()
        Thread.sleep(SETTLE_MS) // the figures come from real background threads, and what must not happen cannot be waited for
        composeRule.waitForIdle()
    }

    protected fun scrollDown() {
        scrolling().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 330f) }
        settle()
    }

    protected fun openTab(tab: String) {
        tap(tab)
        settle()
    }

    protected fun placeIn(tab: String): Float {
        openTab(tab)
        return place()
    }

    protected fun rebuild() {
        activity.recreate()
        settle()
    }

    private companion object {
        const val SETTLE_MS = 150L
    }
}
