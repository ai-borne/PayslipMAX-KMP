package com.payslipmax.pdfparser.subscription

import com.payslipmax.pdfparser.billing.SubscriptionState
import com.payslipmax.pdfparser.billing.SubscriptionState.Active
import com.payslipmax.pdfparser.billing.SubscriptionState.Inactive
import com.payslipmax.pdfparser.billing.SubscriptionState.Unknown
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.testing.FakeBillingManager
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.testSubscriptions
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * WHY (docs/Plan/17 P11): this is the rule that money hangs on, so every combination is written out: what the store says, what the phone has
 * stored, the developer override and the kind of build, for every [FeatureGate]. The tables are the rule in words, not the code again.
 */
class AccessRulesTest {
    private enum class Build(val isDebug: Boolean, val isTestFlight: Boolean) { DEBUG(true, false), TEST_FLIGHT(false, true), STORE(false, false) }

    /** The store's answer and the stored flag, and whether Premium is open when nothing overrides them. */
    private val plainRule =
        listOf(
            Triple(Active(), true, true),
            Triple(Active(), false, true),
            Triple(Inactive, true, false),
            Triple(Inactive, false, false),
            // Offline, or not answered yet: as last stored.
            Triple(Unknown, true, true),
            Triple(Unknown, false, false),
        )

    private suspend fun access(
        store: SubscriptionState,
        stored: Boolean,
        build: Build,
        override: DevOverride?,
        freeLaunch: Boolean = false,
    ): Set<Boolean> {
        val dao = FakePayslipDao().apply { insertSettings(AppSettingsEntity(isPremiumEnabled = stored)) }
        val manager = testSubscriptions(dao, FakeBillingManager(store), isDebug = { build.isDebug }, isFreeLaunch = { freeLaunch }, isTestFlight = { build.isTestFlight })
        override?.let(manager::setDevOverride)
        return FeatureGate.values().map { manager.hasAccess(it) }.toSet()
    }

    private fun expect(
        open: Boolean,
        actual: Set<Boolean>,
        case: String,
    ) = assertEquals(setOf(open), actual, "every gate must be ${if (open) "open" else "locked"}: $case")

    @Test
    fun aStoreBuildFollowsTheStoreAndTheStoredFlagWhateverTheOverrideSays() =
        runTest {
            plainRule.forEach { (store, stored, open) ->
                (listOf(null) + DevOverride.values()).forEach { override ->
                    expect(open, access(store, stored, Build.STORE, override), "$store, stored $stored, override $override")
                }
            }
        }

    @Test
    fun aTestBuildWithoutAnOverrideFollowsTheSameRule() =
        runTest {
            listOf(Build.DEBUG, Build.TEST_FLIGHT).forEach { build ->
                plainRule.forEach { (store, stored, open) ->
                    expect(open, access(store, stored, build, DevOverride.FOLLOW_FLAG), "$build, $store, stored $stored")
                }
            }
        }

    @Test
    fun aTestBuildsOverrideBeatsTheStoreTheFlagAndTheFreeLaunch() =
        runTest {
            listOf(Build.DEBUG, Build.TEST_FLIGHT).forEach { build ->
                plainRule.forEach { (store, stored, _) ->
                    listOf(true, false).forEach { free ->
                        expect(true, access(store, stored, build, DevOverride.FORCE_PRO, free), "$build forced on, $store, stored $stored, free $free")
                        expect(false, access(store, stored, build, DevOverride.FORCE_FREE, free), "$build forced off, $store, stored $stored, free $free")
                    }
                }
            }
        }

    @Test
    fun onlyADebugBuildStartsForcedOn() =
        runTest {
            expect(true, access(Inactive, false, Build.DEBUG, override = null), "a debug build")
            expect(false, access(Inactive, false, Build.TEST_FLIGHT, override = null), "a TestFlight build must show the real paywall")
            expect(false, access(Inactive, false, Build.STORE, override = null), "a store build")
        }

    @Test
    fun theFreeLaunchOpensEverythingInAStoreBuild() =
        runTest {
            plainRule.forEach { (store, stored, _) ->
                expect(true, access(store, stored, Build.STORE, override = null, freeLaunch = true), "$store, stored $stored")
            }
        }
}
