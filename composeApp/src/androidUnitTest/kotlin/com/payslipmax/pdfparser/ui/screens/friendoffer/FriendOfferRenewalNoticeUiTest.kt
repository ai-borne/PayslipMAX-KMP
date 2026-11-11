package com.payslipmax.pdfparser.ui.screens.friendoffer

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import com.payslipmax.pdfparser.billing.SubscriptionState
import com.payslipmax.pdfparser.ui.platform.FriendOfferStore
import com.payslipmax.pdfparser.ui.screens.backupDateText
import com.payslipmax.pdfparser.ui.theme.AppStringsFriendOffer
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

private const val DAY_MS = 24L * 60 * 60 * 1000
private const val NOW = 1_800_000_000_000L

/** The notice composable shows the pure rule's text, reacts to billing state, and rides the Friend Offer flag. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FriendOfferRenewalNoticeUiTest {
    private val expiry = NOW + 3 * DAY_MS
    private val expected = AppStringsFriendOffer.renewalNotice(backupDateText(expiry), FriendOfferStore.PLAY)
    private val freePeriod = SubscriptionState.Active(expirationTimestampMs = expiry, autoRenewing = true, inFreeOfferPeriod = true)

    @Test
    fun showsTheNoticeForAFreePeriodEndingSoon() =
        runComposeUiTest {
            setContent { FriendOfferRenewalNotice(MutableStateFlow(freePeriod), enabled = true, store = FriendOfferStore.PLAY, nowMs = { NOW }) }

            onNodeWithText(expected).assertIsDisplayed()
        }

    @Test
    fun showsNothingWhenTheFlagIsOff() =
        runComposeUiTest {
            setContent { FriendOfferRenewalNotice(MutableStateFlow(freePeriod), enabled = false, store = FriendOfferStore.PLAY, nowMs = { NOW }) }

            assertEquals(0, onAllNodesWithText(expected).fetchSemanticsNodes().size)
        }

    @Test
    fun showsNothingForAPaidYear() =
        runComposeUiTest {
            val paid = freePeriod.copy(inFreeOfferPeriod = false)
            setContent { FriendOfferRenewalNotice(MutableStateFlow(paid), enabled = true, store = FriendOfferStore.PLAY, nowMs = { NOW }) }

            assertEquals(0, onAllNodesWithText(expected).fetchSemanticsNodes().size)
        }
}
