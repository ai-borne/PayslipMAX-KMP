package com.payslipmax.pdfparser

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import com.payslipmax.pdfparser.database.LedgerRecordEntity
import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.testing.SyntheticMonths
import com.payslipmax.pdfparser.ui.theme.AppStrings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** WHY (docs/Plan/17 P9): an officer who looks something up in another tab, or whose phone turns dark, must not have to find the place again. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TabPlacesInTheAppTest : RealAppHarness() {
    private val ledgerAnswers = MutableStateFlow(true)

    override val database: PayslipDao =
        object : PayslipDao by dao {
            override fun getAllLedgerRecords(): Flow<List<LedgerRecordEntity>> =
                flow {
                    ledgerAnswers.first { it }
                    emitAll(dao.getAllLedgerRecords())
                }
        }

    @BeforeTest
    fun storePayslips() =
        runBlocking {
            val newestYear = (1..8).map { 2024 to it } // long enough that no place is changed by the end of the list
            (listOf(2022 to 3, 2023 to 5) + newestYear).forEach { (year, month) ->
                dao.insertPayslip(SyntheticMonths.payslip(year, month, dsopBalance = 1_000_000.0 + year * 100 + month).toEncryptedEntity())
            }
        }

    private fun scrolling() = composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).onFirst()

    /** A list reports 500 for each item above the first one on screen, plus how far that one is scrolled. */
    private fun place() = scrolling().fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

    private fun settle() {
        composeRule.waitForIdle()
        Thread.sleep(SETTLE_MS) // the figures come from real background threads, and what must not happen cannot be waited for
        composeRule.waitForIdle()
    }

    private fun scrollDown() {
        scrolling().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 330f) }
        settle()
    }

    private fun openTab(tab: String) {
        tap(tab)
        settle()
    }

    private fun placeIn(tab: String): Float {
        openTab(tab)
        return place()
    }

    private fun scrollEveryTab() =
        TABS.associateWith { tab ->
            openTab(tab)
            scrollDown()
            place().also { assertTrue(it > 0f, "premise: $tab is scrolled") }
        }

    private fun rebuild() {
        activity.recreate()
        settle()
    }

    private fun openAugust() {
        openTab(AppStrings.navigationHistory)
        scrollListTo("August")
        press("August")
        assertTrue(isShown(AppStrings.explorerHeader), "premise: the payslip page is open")
    }

    @Test
    fun everyTabKeepsItsPlaceWhileOthersAreShown() {
        launch()
        val places = scrollEveryTab()

        assertEquals(places, TABS.associateWith(::placeIn))
    }

    @Test
    fun aTabKeepsItsPlaceWhileAPageIsOpenOnTopOfIt() {
        launch()
        openTab(AppStrings.navigationHistory)
        scrollListTo("August")
        val inHistory = place()
        press("August")
        pressBack()
        assertEquals(inHistory, place())

        openTab(AppStrings.navigationSettings)
        scrollDown()
        val inSettings = place()
        press(AppStrings.settingsHelpFaqTitle)
        pressBack()
        assertEquals(inSettings, place())
    }

    /** Fault 5 of P9: only the tab on screen keeps its place. */
    @Test
    fun aDarkModeSwitchKeepsOnlyTheTabOnScreen() {
        launch()
        val places = scrollEveryTab()

        rebuild()

        assertEquals(places[AppStrings.navigationSettings], place())
        assertEquals(0f, placeIn(AppStrings.navigationHome))
    }

    @Test
    fun withAPinNothingIsDrawnBeforeTheUnlockAndTheTabKeepsItsPlace() {
        setPin()
        launch()
        typePin()
        openTab(AppStrings.navigationSettings)
        scrollDown()
        val before = place()

        rebuild()
        waitFor(AppStrings.lockScreenTitle)
        assertFalse(isShown(AppStrings.navigationHome) || isShown("2024") || isShown("August"))

        typePin()
        settle()
        assertEquals(before, place())
    }

    /** Fault 2 of P9. */
    @Test
    fun aPayslipPageThatIsBeingReadClosesOnADarkModeSwitch() {
        launch()
        openAugust()

        rebuild()

        assertFalse(isShown(AppStrings.explorerHeader))
        assertTrue(isShown(AppStrings.historyHeaderDescription))
    }

    /** Owner decision 2027-01-02: which payslip was open is not written to Android's saved state, so the page closes itself. */
    @Test
    fun afterAndroidKillsTheAppThePayslipPageClosesItself() {
        launch()
        openAugust()

        startAFreshProcess()
        rebuild()

        assertFalse(isShown(AppStrings.explorerHeader))
        assertTrue(isShown(AppStrings.historyHeaderDescription))
    }

    /** Fault 4 of P9: the ledger card is above the top, so the officer does not see it. */
    @Test
    fun aLedgerThatArrivesLateIsHiddenAboveTheTop() {
        ledgerAnswers.value = false
        launch()
        openTab(AppStrings.navigationHistory)
        waitForTheList()

        ledgerAnswers.value = true
        settle()

        assertFalse(isShown(AppStrings.historyLedgerTitle))
        assertEquals(ONE_ITEM, place())
    }

    /**
     * Fault 4 of P9, after a dark-mode switch. The place within the item is lost too: for a moment the rebuilt app draws every year closed, and the
     * list is then too short for it.
     */
    @Test
    fun aLedgerThatArrivesLateMovesHistoryByOneItem() {
        launch()
        openTab(AppStrings.navigationHistory)
        settle()
        scrollDown()
        val before = place()

        ledgerAnswers.value = false
        rebuild()
        ledgerAnswers.value = true
        settle()

        assertTrue(place() > before + ONE_ITEM / 2)
    }

    private companion object {
        const val SETTLE_MS = 150L
        const val ONE_ITEM = 500f
        val TABS = listOf(AppStrings.navigationHome, AppStrings.navigationHistory, AppStrings.navigationInsights, AppStrings.navigationSettings)
    }
}
