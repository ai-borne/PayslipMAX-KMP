package com.payslipmax.pdfparser.subscription

import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.testSubscriptions
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * WHY: the Orders Bank is Premium with no free allowance, and the gate must be real money logic, not hidden behind the free-launch switch:
 * a release build with the launch mode off and no entitlement is locked, an entitled officer is open, and the debug overrides reach both
 * states so the locked screens can be walked. The gate says who may ADD; viewing, deleting and backing up a lapsed officer's Bank is the
 * screens' rule (tested there), because storage never asks the gate.
 */
class Part2OrdersGateTest {
    private suspend fun release(
        premium: Boolean,
        freeLaunch: Boolean = false,
    ) = testSubscriptions(
        FakePayslipDao().apply { insertSettings(AppSettingsEntity(isPremiumEnabled = premium)) },
        isFreeLaunch = { freeLaunch },
    )

    @Test
    fun aReleaseBuildWithoutEntitlementIsLockedAndWithItIsOpen() =
        runTest {
            assertFalse(release(premium = false).hasAccess(FeatureGate.PART2_ORDERS))
            assertTrue(release(premium = true).hasAccess(FeatureGate.PART2_ORDERS))
        }

    @Test
    fun freeLaunchModeOpensItLikeEveryGate() =
        runTest {
            assertTrue(release(premium = false, freeLaunch = true).hasAccess(FeatureGate.PART2_ORDERS))
        }

    @Test
    fun theDebugOverridesReachBothStates() =
        runTest {
            val debug = testSubscriptions(isDebug = { true })
            assertTrue(debug.hasAccess(FeatureGate.PART2_ORDERS), "FORCE_PRO is the debug default")
            debug.setDevOverride(DevOverride.FORCE_FREE)
            assertFalse(debug.hasAccess(FeatureGate.PART2_ORDERS), "FORCE_FREE reaches the locked Bank")
            debug.setDevOverride(DevOverride.FOLLOW_FLAG)
            assertFalse(debug.hasAccess(FeatureGate.PART2_ORDERS), "following the flag, an unentitled officer is locked")
        }
}
