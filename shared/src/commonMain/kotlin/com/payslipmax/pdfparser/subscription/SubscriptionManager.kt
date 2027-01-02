package com.payslipmax.pdfparser.subscription

import com.payslipmax.pdfparser.billing.BillingSource
import com.payslipmax.pdfparser.billing.NoStoreBillingManager
import com.payslipmax.pdfparser.billing.SubscriptionState
import com.payslipmax.pdfparser.logging.Logger
import com.payslipmax.pdfparser.repository.AppSettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch

enum class FeatureGate {
    PREMIUM_INTELLIGENCE,
    WEALTH_OPTIMIZATION,
    TAX_PLANNER,
    DSOP_SIMULATOR,
    ANOMALY_DETECTION,
    CLAIM_GENERATOR,

    /** Gates the offline post-retirement calculators (pension/gratuity/commutation/leave-encashment). */
    RETIREMENT_CALCULATORS,

    /** Gates backup *creation* only. Restore stays free so a new device can always recover its data. */
    BACKUP_RESTORE,

    /**
     * Gates the Claim Guide's paid half: key points, attach, watch-out, authority and details. Titles, one-line
     * answers and title/rule-number search stay free. Whether it is enforced yet is [LaunchFlags.GUIDE_PAYWALL_ENABLED].
     */
    CLAIM_GUIDE,

    /**
     * Gates adding to the Part II Orders Bank (no free allowance). Learn about Part II stays free, and after Premium lapses existing
     * entries and scanned orders can still be viewed, deleted and backed up. Whether it exists yet is [LaunchFlags.PART2_ENABLED].
     */
    PART2_ORDERS,
}

/**
 * Debug-only, 3-state entitlement override for exercising both locked and unlocked UX in dev builds.
 *
 * - [FOLLOW_FLAG]: defer to the store and the stored flag (the production behaviour).
 * - [FORCE_PRO]: grant every gate regardless of the flag (default in debug, preserves prior dev behaviour).
 * - [FORCE_FREE]: deny every gate regardless of the flag (to test locked/teaser UX).
 *
 * The override is in-memory only — it resets to its default on every launch of the process, which is the safe
 * default for a bypass. It is inert in release builds (see [SubscriptionManager]).
 */
enum class DevOverride { FOLLOW_FLAG, FORCE_PRO, FORCE_FREE }

interface SubscriptionService {
    fun hasAccess(feature: FeatureGate): Boolean
}

/**
 * Decides whether Premium is open. Every gated surface asks [hasAccess], or [access] to stay up to date; nothing reads the stored flag itself.
 * One per process (docs/Plan/17 P11), because two would disagree about the override.
 *
 * The store's own [SubscriptionState] is the truth. The flag in the settings row is only the memory of its last answer, used until it answers
 * again (an offline start), so this class is the flag's one writer and writes it from that state alone, never from the result of a purchase.
 *
 * In order, [hasAccess] asks:
 * 1. The [DevOverride], in a debug build or a TestFlight install only. In App Store or Play production it is inert, and the paywall is real.
 * 2. The free launch ([isFreeLaunchModePlatform]): everything is open. Below the override, so that locked screens can still be tested.
 * 3. The store, and the flag while the store has not answered.
 *
 * The providers are injected so that every kind of build can be tested. [scope] must live as long as the app.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SubscriptionManager(
    private val settingsStore: AppSettingsStore,
    private val billing: BillingSource,
    scope: CoroutineScope,
    private val isDebugBuildProvider: () -> Boolean = { isDebugBuild() },
    private val isFreeLaunchModeProvider: () -> Boolean = { isFreeLaunchModePlatform() },
    private val isTestFlightBuildProvider: () -> Boolean = { isTestFlightBuild() },
) : SubscriptionService {
    private val store = MutableStateFlow(billing.current())
    private val storedFlag = MutableStateFlow(false)
    private val _isRead = MutableStateFlow(false)

    /** False until the phone's stored answer has been read. Until then the app draws nothing, or a paying officer would see locks at launch. */
    val isRead: StateFlow<Boolean> = _isRead.asStateFlow()

    private val _devOverride = MutableStateFlow(if (isDebugBuildProvider()) DevOverride.FORCE_PRO else DevOverride.FOLLOW_FLAG)
    val devOverride: StateFlow<DevOverride> = _devOverride.asStateFlow()

    init {
        scope.launch {
            settingsStore.settings.collect {
                storedFlag.value = it.isPremiumEnabled
                _isRead.value = true
            }
        }
        scope.launch {
            store.flatMapLatest { it.subscriptionState }.collect { state ->
                when (state) {
                    is SubscriptionState.Active -> remember(isPremium = true)
                    is SubscriptionState.Inactive -> remember(isPremium = false)
                    is SubscriptionState.Unknown -> Unit // No answer is not a No: what is stored stays.
                }
            }
        }
    }

    /** No-op unless this is a debug build or TestFlight/sandbox install: inert in production. */
    fun setDevOverride(override: DevOverride) {
        if (isOverrideEligible()) _devOverride.value = override
    }

    override fun hasAccess(feature: FeatureGate): Boolean {
        leaveTheStandIn()
        return decide()
    }

    /** [hasAccess] now, and again whenever it changes. */
    fun access(feature: FeatureGate): Flow<Boolean> =
        combine(store.flatMapLatest { it.subscriptionState }, storedFlag, _devOverride) { _, _, _ -> decide() }
            .onStart { leaveTheStandIn() }
            .distinctUntilChanged()

    private fun isOverrideEligible() = isDebugBuildProvider() || isTestFlightBuildProvider()

    /** The same answer for every gate: Premium is one product. */
    private fun decide(): Boolean {
        if (isOverrideEligible()) {
            when (_devOverride.value) {
                DevOverride.FORCE_PRO -> return true
                DevOverride.FORCE_FREE -> return false
                DevOverride.FOLLOW_FLAG -> Unit
            }
        }
        if (isFreeLaunchModeProvider()) return true
        return when (store.value.subscriptionState.value) {
            is SubscriptionState.Active -> true
            is SubscriptionState.Inactive -> false
            is SubscriptionState.Unknown -> storedFlag.value
        }
    }

    /** Asks again for the real store while there was none. Called when a screen asks, so on the main thread, where the store must be built. */
    private fun leaveTheStandIn() {
        if (store.value !is NoStoreBillingManager) return
        billing.current().let { if (it !is NoStoreBillingManager) store.value = it }
    }

    private suspend fun remember(isPremium: Boolean) {
        try {
            settingsStore.update { it.copy(isPremiumEnabled = isPremium) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A full phone, say. The store's answer still counts now, and it is given again at the next launch. The type only, never the row.
            Logger.e("SubscriptionManager", "The Premium flag could not be stored: ${e::class.simpleName}")
        }
    }
}
