package com.payslipmax.pdfparser.ui.screens.friendoffer

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.runComposeUiTest
import com.payslipmax.pdfparser.ui.platform.FriendOfferStore
import com.payslipmax.pdfparser.ui.theme.AppStringsFriendOffer
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

private const val MESSAGE = "hello friend\nhttps://example.test"
private const val RENEWAL = "renewal terms line"

// Buttons inside the sheet's dialog window are clicked via their semantics action: Robolectric does not route touch input to that window.

/**
 * The sheet only relays what it is given: Share and Copy must carry the exact built message, and the privacy and renewal
 * lines must come from [AppStringsFriendOffer], so a friend is never sent text the user could not see first.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FriendOfferUiTest {
    private val config = FriendOfferConfig.DEFAULT

    @Test
    fun sheetShowsMessagePreviewPrivacyAndRenewalLines() =
        runComposeUiTest {
            setContent { FriendOfferSheet(MESSAGE, RENEWAL, onShare = {}, onCopy = {}, onDismiss = {}) }

            onNodeWithText(AppStringsFriendOffer.sheetTitle).assertIsDisplayed()
            onNodeWithText(MESSAGE).assertIsDisplayed()
            onNodeWithText(AppStringsFriendOffer.privacyLine).assertIsDisplayed()
            onNodeWithText(RENEWAL).assertIsDisplayed()
        }

    @Test
    fun shareAndCopyPassTheSameMessage() =
        runComposeUiTest {
            val shared = mutableListOf<String>()
            val copied = mutableListOf<String>()
            setContent { FriendOfferSheet(MESSAGE, RENEWAL, onShare = { shared += it }, onCopy = { copied += it }, onDismiss = {}) }

            onNodeWithText(AppStringsFriendOffer.shareLabel).performSemanticsAction(SemanticsActions.OnClick)
            onNodeWithText(AppStringsFriendOffer.copyLabel).performSemanticsAction(SemanticsActions.OnClick)

            assertEquals(listOf(MESSAGE), shared)
            assertEquals(listOf(MESSAGE), copied)
            waitForIdle()
            onNodeWithText(AppStringsFriendOffer.copiedLabel).assertExists()
        }

    @Test
    fun entryIsAbsentWhenDisabled() =
        runComposeUiTest {
            setContent { FriendOfferSettingsEntry(enabled = false, store = FriendOfferStore.PLAY, config = config, onShare = {}, onCopy = {}) }

            assertEquals(0, onAllNodesWithText(AppStringsFriendOffer.rowTitle).fetchSemanticsNodes().size)
        }

    @Test
    fun entryIsAbsentWhenConfigIsInvalidEvenIfEnabled() =
        runComposeUiTest {
            val broken = config.copy(code = "BAD CODE")
            setContent { FriendOfferSettingsEntry(enabled = true, store = FriendOfferStore.PLAY, config = broken, onShare = {}, onCopy = {}) }

            assertEquals(0, onAllNodesWithText(AppStringsFriendOffer.rowTitle).fetchSemanticsNodes().size)
        }

    @Test
    fun enabledEntryOpensSheetAndSharesAndCopiesTheMessageOnPlay() = entryRoundTrip(FriendOfferStore.PLAY)

    @Test
    fun enabledEntryOpensSheetAndSharesAndCopiesTheMessageOnAppStore() = entryRoundTrip(FriendOfferStore.APP_STORE)

    private fun entryRoundTrip(store: FriendOfferStore) =
        runComposeUiTest {
            val expected = assertNotNull(FriendOfferMessage.forStore(store, config))
            val shared = mutableListOf<String>()
            val copied = mutableListOf<String>()
            setContent {
                FriendOfferSettingsEntry(enabled = true, store = store, config = config, onShare = { shared += it }, onCopy = { copied += it })
            }

            assertEquals(0, onAllNodesWithText(AppStringsFriendOffer.sheetTitle).fetchSemanticsNodes().size)
            onNodeWithText(AppStringsFriendOffer.rowTitle).performClick()
            onNodeWithText(AppStringsFriendOffer.sheetTitle).assertIsDisplayed()
            val renewal = AppStringsFriendOffer.renewalLine(store, config)
            // Shown exactly once: inside the message when the message already carries it (Play), else as the separate line (App Store).
            assertEquals(1, onAllNodesWithText(renewal, substring = true).fetchSemanticsNodes().size)
            onNodeWithText(AppStringsFriendOffer.shareLabel).performSemanticsAction(SemanticsActions.OnClick)
            onNodeWithText(AppStringsFriendOffer.copyLabel).performSemanticsAction(SemanticsActions.OnClick)

            assertEquals(listOf(expected), shared)
            assertEquals(listOf(expected), copied)
        }
}
