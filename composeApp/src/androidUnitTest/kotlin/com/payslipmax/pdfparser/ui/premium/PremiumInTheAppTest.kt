package com.payslipmax.pdfparser.ui.premium

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import com.payslipmax.pdfparser.RealAppHarness
import com.payslipmax.pdfparser.billing.PurchaseFailure
import com.payslipmax.pdfparser.billing.PurchaseResult
import com.payslipmax.pdfparser.billing.SubscriptionState
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.subscription.DevOverride
import com.payslipmax.pdfparser.subscription.SubscriptionManager
import com.payslipmax.pdfparser.subscription.isDebugBuild
import com.payslipmax.pdfparser.ui.theme.AppStrings
import com.payslipmax.pdfparser.ui.theme.AppStringsPremium
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * WHY (docs/Plan/17 P11, S3 and S4): Android builds the screens anew at a dark-mode switch. In the middle of paying, that closed the sheet, lost the
 * answer and left every button off for good. The sheet must come back, but never over the lock screen and never before the settings are read.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PremiumInTheAppTest : RealAppHarness() {
    /** While set, the phone has not said yet whether there is a PIN and who has Premium. */
    private var settingsAnswer: CompletableDeferred<Unit>? = null
    override val database: PayslipDao =
        object : PayslipDao by dao {
            override fun getSettingsFlow(): Flow<AppSettingsEntity?> =
                flow {
                    settingsAnswer?.await()
                    emitAll(dao.getSettingsFlow())
                }
        }

    private val subscriptions get() = GlobalContext.get().get<SubscriptionManager>()
    private val sheet = AppStrings.settingsPremiumPlanTitle

    private fun openTheSheet() {
        subscriptions.setDevOverride(DevOverride.FOLLOW_FLAG)
        store.fakeFormattedPrice = "₹ 199.00"
        tap(AppStrings.navigationSettings)
        waitFor(AppStrings.settingsPremiumPlanUpgradeTitle)
        press(AppStrings.settingsPremiumPlanUpgradeTitle)
        waitFor(sheet)
    }

    private fun button(text: String) = composeRule.onNode(hasText(text) and hasClickAction())

    @Test
    fun aRestoreAndAPurchaseSurviveADarkModeSwitchAndTheirLineIsShown() {
        launch()
        openTheSheet()
        listOf(AppStrings.settingsRestorePurchasesTitle, AppStrings.settingsPremiumUpgradeBtn).forEach { job ->
            store.answer = PurchaseResult.Failed(PurchaseFailure.NO_CONNECTION)
            store.hold()
            press(job)
            activity.recreate()
            waitFor(sheet)
            button(AppStrings.btnCancel).assertIsNotEnabled()

            store.release()
            waitFor(if (job == AppStrings.settingsRestorePurchasesTitle) AppStringsPremium.restoreNoConnection else AppStringsPremium.purchaseNoConnection)
            button(AppStrings.settingsPremiumUpgradeBtn).assertIsEnabled()
        }
        assertEquals(1 to 1, store.restores to store.purchases)
    }

    @Test
    fun aResultThatCameWhileTheSheetWasClosedWaitsForTheNextOne() {
        launch()
        openTheSheet()
        store.answer = PurchaseResult.Pending
        store.hold()
        press(AppStrings.settingsPremiumUpgradeBtn)
        pressBackInTheSheet()
        assertFalse(isShown(sheet))

        store.release()
        press(AppStrings.settingsPremiumPlanUpgradeTitle)
        waitFor(AppStringsPremium.purchasePending)

        press(AppStrings.btnCancel)
        press(AppStrings.settingsPremiumPlanUpgradeTitle)
        waitFor(sheet)
        assertFalse(isShown(AppStringsPremium.purchasePending), "read and put away")
    }

    /** The owner's addition to Q9. */
    @Test
    fun withAPinTheSheetComesBackOnlyAfterTheSettingsAreReadAndThePinIsTyped() {
        setPin()
        launch()
        typePin()
        openTheSheet()

        settingsAnswer = CompletableDeferred()
        activity.recreate()
        composeRule.waitForIdle()
        assertFalse(isShown(sheet), "nothing at all before the phone has said whether there is a PIN")
        assertFalse(isShown(AppStrings.lockScreenTitle))

        settingsAnswer?.complete(Unit)
        waitFor(AppStrings.lockScreenTitle)
        assertFalse(isShown(sheet), "never over the lock screen")

        typePin()
        waitFor(sheet)
    }

    /** "Not read yet" must not draw a locked screen for someone who paid. */
    @Test
    fun nothingIsDrawnUntilItIsKnownWhoHasPremium() {
        runBlocking { dao.insertSettings(AppSettingsEntity(isPremiumEnabled = true)) }
        settingsAnswer = CompletableDeferred()
        launch()
        composeRule.waitForIdle()
        assertFalse(isShown(AppStrings.navigationSettings))

        settingsAnswer?.complete(Unit)
        waitFor(AppStrings.navigationSettings)
        subscriptions.setDevOverride(DevOverride.FOLLOW_FLAG)
        tap(AppStrings.navigationSettings)
        waitFor(AppStrings.settingsPremiumPlanActive)
    }

    @Test
    fun theOverrideSurvivesADarkModeSwitchAndOneOwnerListensToTheStore() {
        runBlocking { dao.insertSettings(AppSettingsEntity(isPremiumEnabled = true)) }
        launch()
        subscriptions.setDevOverride(DevOverride.FORCE_FREE)
        waitFor(AppStrings.navigationHome)
        val listening = store.listeners

        activity.recreate()
        waitFor(AppStrings.navigationHome)

        assertEquals(listening, store.listeners, "a second writer of the flag must not start")
        tap(AppStrings.navigationSettings)
        // In a store build the override does nothing, so the officer who paid keeps what they paid for.
        waitFor(if (isDebugBuild()) AppStrings.settingsPremiumPlanUpgradeTitle else AppStrings.settingsPremiumPlanActive)
    }

    @Test
    fun anEntitlementThatArrivesAfterTheSheetClosedOpensTheOpenScreenAndAnExpiryLocksIt() {
        launch()
        openTheSheet()
        store.answer = PurchaseResult.NotActiveYet
        press(AppStrings.settingsPremiumUpgradeBtn)
        waitFor(AppStringsPremium.purchaseNotActiveYet)
        assertTrue(isShown(AppStrings.settingsPremiumPlanUpgradeTitle), "the card must not say Premium")
        press(AppStrings.btnCancel)

        store.setSubscriptionState(SubscriptionState.Active())
        waitFor(AppStrings.settingsPremiumPlanActive)
        store.setSubscriptionState(SubscriptionState.Inactive)
        waitFor(AppStrings.settingsPremiumPlanUpgradeTitle)
    }

    /** Back on the sheet's own window; while a purchase runs, Cancel is off but the sheet can still be put away. */
    private fun pressBackInTheSheet() {
        org.robolectric.shadows.ShadowDialog.getLatestDialog().let { dialog -> activity.onActivity { dialog.onBackPressed() } }
        composeRule.waitUntil(WAIT_MS) { !isShown(sheet) }
    }
}
