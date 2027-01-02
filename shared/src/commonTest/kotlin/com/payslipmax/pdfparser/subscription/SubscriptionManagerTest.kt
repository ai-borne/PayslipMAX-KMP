package com.payslipmax.pdfparser.subscription

import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.testSubscriptions
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SubscriptionManagerTest {
    private val dao = FakePayslipDao()

    /** The flag as the phone has it stored; no store answers in these tests. */
    private suspend fun store(isPremium: Boolean) = dao.insertSettings(AppSettingsEntity(isPremiumEnabled = isPremium))

    private suspend fun debugManager(premium: Boolean): SubscriptionManager {
        store(premium)
        return testSubscriptions(dao, isDebug = { true })
    }

    private suspend fun releaseManager(premium: Boolean): SubscriptionManager {
        store(premium)
        return testSubscriptions(dao)
    }

    @Test
    fun testDefaultOverrideIsForceProInDebug() =
        runTest {
            val manager = debugManager(false)
            assertEquals(DevOverride.FORCE_PRO, manager.devOverride.value)
            assertTrue(manager.hasAccess(FeatureGate.PREMIUM_INTELLIGENCE))
        }

    @Test
    fun testDefaultOverrideIsFollowFlagInRelease() =
        runTest {
            val manager = releaseManager(false)
            assertEquals(DevOverride.FOLLOW_FLAG, manager.devOverride.value)
        }

    @Test
    fun testForceFreeBlocksEvenWhenFlagTrue() =
        runTest {
            val manager = debugManager(true)
            manager.setDevOverride(DevOverride.FORCE_FREE)
            for (gate in FeatureGate.values()) {
                assertFalse(manager.hasAccess(gate), "FORCE_FREE must block $gate even when flag=true")
            }
        }

    @Test
    fun testForceProGrantsWhenFlagFalse() =
        runTest {
            val manager = debugManager(false)
            manager.setDevOverride(DevOverride.FORCE_PRO)
            for (gate in FeatureGate.values()) {
                assertTrue(manager.hasAccess(gate), "FORCE_PRO must grant $gate even when flag=false")
            }
        }

    @Test
    fun testFollowFlagTracksFlag() =
        runTest {
            val manager = debugManager(false)
            manager.setDevOverride(DevOverride.FOLLOW_FLAG)

            assertFalse(manager.hasAccess(FeatureGate.PREMIUM_INTELLIGENCE))
            store(true)
            assertTrue(manager.hasAccess(FeatureGate.PREMIUM_INTELLIGENCE))
        }

    @Test
    fun testOverrideSetterInertInRelease() =
        runTest {
            val manager = releaseManager(false)
            manager.setDevOverride(DevOverride.FORCE_PRO)

            // Setter is a no-op in release: override stays at default and gating follows the flag only.
            assertEquals(DevOverride.FOLLOW_FLAG, manager.devOverride.value)
            assertFalse(manager.hasAccess(FeatureGate.PREMIUM_INTELLIGENCE))
        }

    @Test
    fun testReleaseIgnoresAnyOverrideAndFollowsFlag() =
        runTest {
            val manager = releaseManager(false)
            assertFalse(manager.hasAccess(FeatureGate.PREMIUM_INTELLIGENCE))
            store(true)
            assertTrue(manager.hasAccess(FeatureGate.PREMIUM_INTELLIGENCE))
        }

    @Test
    fun testAllGatesAccessibleWhenFlagTrue() =
        runTest {
            val manager = releaseManager(true)
            for (gate in FeatureGate.values()) {
                assertTrue(manager.hasAccess(gate))
            }
        }

    @Test
    fun testFreeLaunchModeGrantsEveryGateInReleaseRegardlessOfFlagOrBilling() =
        runTest {
            val manager = testSubscriptions(isFreeLaunch = { true })
            for (gate in FeatureGate.values()) {
                assertTrue(manager.hasAccess(gate), "free launch mode must grant $gate even with no billing/flag")
            }
        }

    @Test
    fun testDebugForceFreeStillBlocksEvenWhenFreeLaunchModeIsOn() =
        runTest {
            val manager = testSubscriptions(isDebug = { true }, isFreeLaunch = { true })
            manager.setDevOverride(DevOverride.FORCE_FREE)
            for (gate in FeatureGate.values()) {
                assertFalse(manager.hasAccess(gate), "FORCE_FREE must still block $gate so QA can test locked UX during free launch")
            }
        }

    @Test
    fun testTestFlightBuildCanForceFreeToRevealRealPaywallWithoutTouchingFreeLaunchFlag() =
        runTest {
            // Phase 7: production flag stays true (free), but a TestFlight/sandbox install is override-eligible.
            val manager = testSubscriptions(isFreeLaunch = { true }, isTestFlight = { true })
            manager.setDevOverride(DevOverride.FORCE_FREE)
            for (gate in FeatureGate.values()) {
                assertFalse(manager.hasAccess(gate), "TestFlight FORCE_FREE must reach the real paywall even though production free-launch mode is on")
            }
        }

    @Test
    fun testOverrideStaysInertInRealProductionEvenWithFreeLaunchModeOff() =
        runTest {
            // Not debug, not TestFlight: this is the real App Store production shape.
            val manager = testSubscriptions()
            manager.setDevOverride(DevOverride.FORCE_PRO)
            assertEquals(DevOverride.FOLLOW_FLAG, manager.devOverride.value, "override setter must be a no-op in real production")
            assertFalse(manager.hasAccess(FeatureGate.PREMIUM_INTELLIGENCE))
        }

    @Test
    fun testIosAndAndroidFreeLaunchFlagsAreReadIndependently() =
        runTest {
            // A test double standing in for isFreeLaunchModePlatform(): each platform's manager only
            // reacts to its own flag, proving the flags aren't accidentally coupled through a shared read.
            var iosFlag = true
            var androidFlag = true
            val iosManager = testSubscriptions(isFreeLaunch = { iosFlag })
            val androidManager = testSubscriptions(isFreeLaunch = { androidFlag })

            assertTrue(iosManager.hasAccess(FeatureGate.PREMIUM_INTELLIGENCE))
            assertTrue(androidManager.hasAccess(FeatureGate.PREMIUM_INTELLIGENCE))

            iosFlag = false
            assertFalse(iosManager.hasAccess(FeatureGate.PREMIUM_INTELLIGENCE), "iOS gate must follow only its own flag")
            assertTrue(androidManager.hasAccess(FeatureGate.PREMIUM_INTELLIGENCE), "Android gate must stay unaffected by iOS's flag flipping")
        }

    @Test
    fun theClaimGuideGateFollowsTheSameRulesAsEveryOtherGate() =
        runTest {
            // Plan E5: one FeatureGate value, no special case in hasAccess; the paywall switch lives above it (guideUnlocked).
            val release = releaseManager(false)
            assertFalse(release.hasAccess(FeatureGate.CLAIM_GUIDE))
            store(true)
            assertTrue(release.hasAccess(FeatureGate.CLAIM_GUIDE))

            val debug = debugManager(true)
            assertTrue(debug.hasAccess(FeatureGate.CLAIM_GUIDE), "FORCE_PRO is the debug default")
            debug.setDevOverride(DevOverride.FORCE_FREE)
            assertFalse(debug.hasAccess(FeatureGate.CLAIM_GUIDE), "FORCE_FREE reaches the locked Guide")

            val freeLaunch = testSubscriptions(isFreeLaunch = { true })
            assertTrue(freeLaunch.hasAccess(FeatureGate.CLAIM_GUIDE), "free-launch mode opens it like every gate")
        }
}
