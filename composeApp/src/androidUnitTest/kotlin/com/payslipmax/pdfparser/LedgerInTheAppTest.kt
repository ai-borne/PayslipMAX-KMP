package com.payslipmax.pdfparser

import android.os.Looper
import com.payslipmax.pdfparser.database.LedgerRecordEntity
import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.ui.LEDGER_WAIT
import com.payslipmax.pdfparser.ui.theme.AppStrings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.toJavaDuration

/** WHY (owner, 2027-01-02): the ledger adds a card to History and a chart to Insights. Neither may move the officer's place, or keep the payslips away. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LedgerInTheAppTest : TabsHarness() {
    private val ledgerAnswers = MutableStateFlow(true)
    private var ledgerFailure: Exception? = null

    override val database: PayslipDao =
        object : PayslipDao by dao {
            override fun getAllLedgerRecords(): Flow<List<LedgerRecordEntity>> =
                flow {
                    ledgerFailure?.let { throw it }
                    ledgerAnswers.first { it }
                    emitAll(dao.getAllLedgerRecords())
                }
        }

    /** Old fault: the card was added above the top, where the officer did not see it. */
    @Test
    fun aLedgerThatArrivesLateIsShownAtTheTop() {
        ledgerAnswers.value = false
        launch()
        openTab(AppStrings.navigationHistory)

        ledgerAnswers.value = true
        waitForTheList()
        settle()

        assertTrue(isShown(AppStrings.historyLedgerTitle))
        assertEquals(0f, place())
    }

    /** Old fault: History came back one item lower, Insights even further down. */
    @Test
    fun aLedgerThatArrivesLateMovesNothing() {
        launch()
        listOf(AppStrings.navigationHistory, AppStrings.navigationInsights).forEach { tab ->
            openTab(tab)
            repeat(2) { scrollDown() } // far enough down that Insights, whose chart grows with the ledger, would move
            val before = place()

            ledgerAnswers.value = false
            rebuild()
            ledgerAnswers.value = true
            waitForTheList()
            settle()

            assertEquals(before, place(), tab)
        }
    }

    private fun assertPayslipsAreShownWithoutALedger() {
        listOf(AppStrings.navigationHistory, AppStrings.navigationInsights).forEach { tab ->
            openTab(tab)
            shadowOf(Looper.getMainLooper()).idleFor(LEDGER_WAIT.toJavaDuration()) // Robolectric's clock stands still by itself
            waitForTheList()
            assertFalse(isShown(AppStrings.historyLedgerTitle))
        }
        openHistory()
        assertTrue(scrollListTo("August"))
    }

    /** Owner, 2027-01-02: the ledger must never block History or Insights. */
    @Test
    fun aLedgerThatNeverAnswersDoesNotKeepThePayslipsAway() {
        ledgerAnswers.value = false
        launch()
        assertPayslipsAreShownWithoutALedger()
    }

    @Test
    fun aLedgerThatCannotBeReadDoesNotKeepThePayslipsAway() {
        ledgerFailure = IllegalStateException("made up")
        launch()
        assertPayslipsAreShownWithoutALedger()
    }
}
