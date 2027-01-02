package com.payslipmax.pdfparser.billing

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/** WHY (docs/Plan/17 P11, S8): the stand-in that the app shipped before gave Premium away on Restore. */
class NoStoreBillingManagerTest {
    @Test
    fun itSellsAndRestoresNothingAndNeverSaysNotSubscribed() =
        runTest {
            val standIn = NoStoreBillingManager()

            assertIs<PurchaseResult.Failed>(standIn.launchBillingFlow())
            assertIs<PurchaseResult.Failed>(standIn.restorePurchases())

            assertEquals(SubscriptionState.Unknown, standIn.subscriptionState.value, "Inactive would erase the flag of an officer who paid")
            assertNull(standIn.getFormattedPrice())
            assertNull(standIn.anonymousAppUserId())
        }
}
