package com.payslipmax.pdfparser

import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.testing.SyntheticMonths
import com.payslipmax.pdfparser.ui.screens.formatVal
import com.payslipmax.pdfparser.ui.theme.AppStrings
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** WHY (docs/Plan/17 P9): an officer who looks something up in another tab, or whose phone turns dark, must not have to find the place again. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TabPlacesInTheAppTest : TabsHarness() {
    private fun scrollEveryTab() =
        TABS.associateWith { tab ->
            openTab(tab)
            scrollDown()
            place().also { assertTrue(it > 0f, "premise: $tab is scrolled") }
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

    /** Old fault: only the tab on screen kept its place. */
    @Test
    fun everyTabKeepsItsPlaceOverADarkModeSwitch() {
        launch()
        val places = scrollEveryTab()

        rebuild()

        assertEquals(places[AppStrings.navigationSettings], place(), "the tab on screen")
        assertEquals(places, TABS.associateWith(::placeIn))
    }

    /** Owner decision 2027-01-02: four scroll numbers may be kept by Android; nothing of a payslip is. */
    @Test
    fun everyTabKeepsItsPlaceWhenAndroidKillsTheApp() {
        launch()
        val places = scrollEveryTab()

        startAFreshProcess()
        rebuild()

        assertEquals(places, TABS.associateWith(::placeIn))
    }

    @Test
    fun withAPinNothingIsDrawnBeforeTheUnlockAndEveryTabKeepsItsPlace() {
        setPin()
        launch()
        typePin()
        val places = scrollEveryTab()

        rebuild()
        waitFor(AppStrings.lockScreenTitle)
        assertFalse(isShown(AppStrings.navigationHome) || isShown("2024") || isShown("August"))

        typePin()
        assertEquals(places, TABS.associateWith(::placeIn))
    }

    /** Old fault: the rebuilt app had forgotten which payslip was open, and closed the page. */
    @Test
    fun aPayslipPageThatIsBeingReadStaysOverADarkModeSwitch() {
        launch()
        openAugust()

        rebuild()
        waitFor(AppStrings.explorerHeader)
        assertTrue(isShown(AUGUST_NET_PAY), "the same payslip")

        pressBack()
        assertTrue(isShown(AppStrings.historyHeaderDescription))
    }

    @Test
    fun withAPinThePayslipBeingReadWaitsUnseenBehindTheLock() {
        setPin()
        launch()
        typePin()
        openAugust()

        rebuild()
        waitFor(AppStrings.lockScreenTitle)
        assertFalse(isShown(AppStrings.explorerHeader) || isShown(AUGUST_NET_PAY))

        typePin()
        waitFor(AppStrings.explorerHeader)
        assertTrue(isShown(AUGUST_NET_PAY))
    }

    @Test
    fun aPayslipPageClosesWhenItsPayslipIsDeleted() {
        launch()
        openAugust()

        runBlocking { dao.deletePayslip("08/2024") }
        settle()

        waitFor(AppStrings.historyHeaderDescription)
        assertFalse(isShown(AppStrings.explorerHeader))
    }

    @Test
    fun aYearTheOfficerClosedStaysClosedOverADarkModeSwitch() {
        launch()
        openHistory()
        scrollListTo("2024")
        press("2024")
        assertFalse(scrollListTo("August"), "premise: 2024 is closed")

        rebuild()
        waitForTheList()

        assertFalse(scrollListTo("August"))
    }

    /** WHY: the years are followed from the launch on, as before P9. Otherwise a year that was the newest until this import would be found closed. */
    @Test
    fun aYearThatWasTheNewestStaysOpenWhenANewerOneIsImportedBeforeHistoryIsOpened() {
        launch()
        openTab(AppStrings.navigationHome)
        place() // waits until the payslips have been read: 2024 has been the newest year

        runBlocking { dao.insertPayslip(SyntheticMonths.payslip(2025, 1, dsopBalance = 1_300_000.0).toEncryptedEntity()) }
        settle()

        openHistory()
        composeRule.waitUntil(WAIT_MS) { scrollListTo("2025") }
        assertTrue(scrollListTo("August"))
    }

    /** Owner decision 2027-01-02: which payslip was open is not written to Android's saved state, so the page closes itself. */
    @Test
    fun afterAndroidKillsTheAppThePayslipPageClosesItself() {
        launch()
        openAugust()

        startAFreshProcess()
        rebuild()

        waitFor(AppStrings.historyHeaderDescription)
        assertFalse(isShown(AppStrings.explorerHeader))
    }

    private companion object {
        val AUGUST = SyntheticMonths.payslip(2024, 8, dsopBalance = 1_000_000.0 + 2024 * 100 + 8)

        /** Only the payslip page of August 2024 prints it like this. */
        val AUGUST_NET_PAY = "₹${formatVal(AUGUST.summary.netRemittance)}"
        val TABS = listOf(AppStrings.navigationHome, AppStrings.navigationHistory, AppStrings.navigationInsights, AppStrings.navigationSettings)
    }
}
