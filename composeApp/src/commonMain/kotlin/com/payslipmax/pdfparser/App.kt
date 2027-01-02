package com.payslipmax.pdfparser

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import com.payslipmax.pdfparser.nav.AppNavState
import com.payslipmax.pdfparser.nav.rememberDetailStateKeeper
import com.payslipmax.pdfparser.onboarding.OnboardingManager
import com.payslipmax.pdfparser.ui.*
import com.payslipmax.pdfparser.ui.components.AppBottomBar
import com.payslipmax.pdfparser.ui.components.dismissKeyboardOnTapOutside
import com.payslipmax.pdfparser.ui.corrections.EndCorrectionsWithThePayslipPage
import com.payslipmax.pdfparser.ui.modeldownload.StartModelDownload
import com.payslipmax.pdfparser.ui.screens.BaseModelDownloadBanner
import com.payslipmax.pdfparser.ui.screens.DashboardScreen
import com.payslipmax.pdfparser.ui.screens.HistoryScreen
import com.payslipmax.pdfparser.ui.screens.InsightsScreen
import com.payslipmax.pdfparser.ui.screens.LockScreen
import com.payslipmax.pdfparser.ui.screens.SettingsScreen
import com.payslipmax.pdfparser.ui.screens.guide.GuideCardRoute
import com.payslipmax.pdfparser.ui.screens.guide.GuideNavState
import com.payslipmax.pdfparser.ui.screens.guide.GuideNavStateSaver
import com.payslipmax.pdfparser.ui.screens.guide.GuideTabRoute
import com.payslipmax.pdfparser.ui.screens.guide.GuideWarmUp
import com.payslipmax.pdfparser.ui.screens.guide.isGuideEnabled
import com.payslipmax.pdfparser.ui.settings.PreferredTheme
import org.koin.compose.koinInject

enum class Screen {
    Dashboard,
    History,
    Insights,
    Settings,
    Representation,
    TaxPlanning,
    RetirementPlanning,
    RetirementCalculators,
    HelpLegal,
    FAQ,
    PrivacyPolicy,
    PayslipReplica,
    PremiumFeatures,
    PayAudit,

    /** Claim Guide tab root (behind the `LaunchFlags.GUIDE_ENABLED` kill switch); the Guide keeps its own stack inside the tab, see [GuideNavState]. */
    Guide,

    /**
     * A Claim Guide card pushed as a normal detail from a Pay Audit finding (E7). It carries no argument: the card id is
     * the pending target in the app-scoped `GuideViewModel`, so a restored `GuideCard` with no target pops itself.
     */
    GuideCard,
}

/** The bottom-tab roots; the remaining [Screen] values are pushed detail screens. */
internal val Screen.isTabRoot: Boolean
    get() =
        this == Screen.Dashboard || this == Screen.History || this == Screen.Insights || this == Screen.Guide ||
            this == Screen.Settings

/**
 * @param navState hoisted so iOS can share one instance between the root Compose tree and its
 *   [com.payslipmax.pdfparser.nav.NavBridge]; Android uses the default `rememberSaveable` instance.
 * @param nativeDetailNavigator when non-null (iOS), a detail navigation request is routed to the
 *   native `UINavigationController` instead of being rendered inline, and the root tree keeps
 *   showing tab content + bottom bar (the pushed native VC covers it). Null on Android, where
 *   details render inline via [AppNavState.push].
 */
@Composable
fun App(
    viewModel: PayslipViewModel,
    onPickPdf: (onResult: (ByteArray, String) -> Unit) -> Unit,
    onOpenPdf: (pdfBytes: ByteArray, filename: String) -> Unit,
    onPickBackup: (onResult: (String) -> Unit) -> Unit = {},
    navState: AppNavState = rememberSaveable(saver = AppNavStateSaver) { AppNavState() },
    // Hoisted here, above the lock screen, so locking and switching tabs keep the user's place in the Guide. Null
    // while the kill switch is off: no Guide tab or route, and R8 drops all Guide code.
    guideNavState: GuideNavState? = if (isGuideEnabled()) rememberSaveable(saver = GuideNavStateSaver) { GuideNavState() } else null,
    nativeDetailNavigator: ((Screen) -> Unit)? = null,
    onboardingManager: OnboardingManager = koinInject(),
) {
    val uiState by viewModel.uiState.collectAsState()
    StartModelDownload() // here, above the lock: the download must not wait for the PIN
    EndCorrectionsWithThePayslipPage(navState)
    PreferredTheme {
        if (!uiState.appIntegrityStatus.isAllowedToRun) {
            com.payslipmax.pdfparser.ui.screens.SideloadBlockedScreen(
                reason =
                    (uiState.appIntegrityStatus as? com.payslipmax.pdfparser.domain.AppIntegrityStatus.Sideloaded)?.reason
                        ?: (uiState.appIntegrityStatus as? com.payslipmax.pdfparser.domain.AppIntegrityStatus.Tampered)?.reason,
            )
        } else if (!uiState.isLockSettingRead) {
            // Nothing is drawn yet: with a PIN set, no payslip may show before the lock setting has been read.
        } else if (uiState.isLockEnabled && uiState.isAppLocked) {
            // No BackHandler is composed here, so system back falls through to the OS default
            // (backgrounding the app) — locked content can never be revealed via back (decision 5).
            LaunchedEffect(Unit) { guideNavState?.discardTransientForms() } // a lock drops a half-filled TA/DA worksheet and any Learn search text, which the Guide's stack outlives
            LockScreen(
                onUnlock = { pin -> viewModel.verifyPin(pin) },
                onPickPdf = onPickPdf,
                onResetPin = { bytes, pwd, _, onResult ->
                    viewModel.resetPinWithPdf(bytes, pwd, onResult)
                },
            )
        } else {
            if (guideNavState != null) GuideWarmUp() // null = kill switch off: nothing is loaded
            MainContentWithOnboarding(
                navState = navState,
                guideNavState = guideNavState,
                viewModel = viewModel,
                onPickPdf = onPickPdf,
                onOpenPdf = onOpenPdf,
                onPickBackup = onPickBackup,
                nativeDetailNavigator = nativeDetailNavigator,
                onboardingManager = onboardingManager,
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun MainScaffold(
    navState: AppNavState,
    guideNavState: GuideNavState?,
    viewModel: PayslipViewModel,
    onPickPdf: (onResult: (ByteArray, String) -> Unit) -> Unit,
    onOpenPdf: (pdfBytes: ByteArray, filename: String) -> Unit,
    onPickBackup: (onResult: (String) -> Unit) -> Unit,
    nativeDetailNavigator: ((Screen) -> Unit)?,
    suppressUploadCoachmark: Boolean = false,
) {
    // On iOS details are hosted as native VCs covering this tree, so the root scaffold keeps showing tab content + bottom bar and never handles back itself (native nav owns it).
    val hostDetailsNatively = nativeDetailNavigator != null
    Scaffold(
        bottomBar = {
            // Detail screens are pushed on top and hide the tab bar (decision 8) — but on iOS the
            // native VC covers the whole root tree, so the bar stays here (hidden behind it).
            if (hostDetailsNatively || navState.activeDetail == null) MainBottomBar(navState, guideNavState)
        },
    ) { paddingValues ->
        // System back pops a pushed detail; at a tab root it stays disabled so back exits.
        // Never enabled on iOS — the native UINavigationController handles back there.
        @Suppress("DEPRECATION")
        BackHandler(enabled = !hostDetailsNatively && navState.activeDetail != null) { navState.pop() }
        // Scaffold already applies the safe-area inset via paddingValues here; consume it so a
        // screen's own detailScreenSafeArea() resolves to ~0 on this path (no double padding) while
        // still applying on a standalone iOS detail VC, which has no ancestor to consume it.
        Column(modifier = Modifier.padding(paddingValues).consumeWindowInsets(paddingValues).dismissKeyboardOnTapOutside()) {
            BaseModelDownloadBanner()
            Box(modifier = Modifier.weight(1f)) {
                ScreenContent(
                    navState = navState,
                    guideNavState = guideNavState,
                    viewModel = viewModel,
                    onPickPdf = onPickPdf,
                    onOpenPdf = onOpenPdf,
                    onPickBackup = onPickBackup,
                    nativeDetailNavigator = nativeDetailNavigator,
                    suppressUploadCoachmark = suppressUploadCoachmark,
                )
            }
        }
    }
}

@Composable
private fun MainBottomBar(
    navState: AppNavState,
    guideNavState: GuideNavState?,
) {
    AppBottomBar(
        currentScreen = navState.currentTab,
        onNavigate = { navState.switchTab(it) },
        showGuide = guideNavState != null,
        onGuideReselected = { guideNavState?.popToHome() },
    )
}

@Composable
private fun ScreenContent(
    navState: AppNavState,
    guideNavState: GuideNavState?,
    viewModel: PayslipViewModel,
    onPickPdf: (onResult: (ByteArray, String) -> Unit) -> Unit,
    onOpenPdf: (pdfBytes: ByteArray, filename: String) -> Unit,
    onPickBackup: (onResult: (String) -> Unit) -> Unit,
    nativeDetailNavigator: ((Screen) -> Unit)?,
    suppressUploadCoachmark: Boolean,
) {
    val activeDetail = navState.activeDetail
    val detailKeeper = rememberDetailStateKeeper(navState.detailStack)
    if (activeDetail != null && nativeDetailNavigator == null) {
        // A pushed detail can itself open a further detail (e.g. the Premium catalog → Tax/DSOP screens):
        // tab roots switch tabs, detail screens push on top (SSOT via isTabRoot).
        val onNavigateFromDetail: (Screen) -> Unit = { if (it.isTabRoot) navState.switchTab(it) else navState.push(it) }
        detailKeeper.Provide {
            DetailContent(
                detail = activeDetail,
                viewModel = viewModel,
                onBack = { navState.pop() },
                onOpenPdf = onOpenPdf,
                onNavigateTo = onNavigateFromDetail,
            )
        }
    } else {
        // Route by destination: tab roots switch tabs; detail screens push natively on iOS
        // (nativeDetailNavigator) or render inline on Android (SSOT via isTabRoot).
        val onNavigate: (Screen) -> Unit = {
            if (it.isTabRoot) navState.switchTab(it) else nativeDetailNavigator?.invoke(it) ?: navState.push(it)
        }
        TabRootContent(navState.currentTab, guideNavState, viewModel, onNavigate, onPickPdf, onOpenPdf, onPickBackup, suppressUploadCoachmark)
    }
}

@Composable
private fun TabRootContent(
    tab: Screen,
    guideNavState: GuideNavState?,
    viewModel: PayslipViewModel,
    onNavigate: (Screen) -> Unit,
    onPickPdf: (onResult: (ByteArray, String) -> Unit) -> Unit,
    onOpenPdf: (pdfBytes: ByteArray, filename: String) -> Unit,
    onPickBackup: (onResult: (String) -> Unit) -> Unit,
    suppressUploadCoachmark: Boolean,
) {
    when (tab) {
        Screen.History ->
            HistoryScreen(
                viewModel = viewModel,
                onOpenPdf = onOpenPdf,
                onNavigateToInsights = { onNavigate(Screen.Insights) },
                onOpenPayslipDetail = { payslip ->
                    viewModel.selectHistoryDetailPayslip(payslip.dateStr)
                    onNavigate(Screen.PayslipReplica)
                },
            )
        Screen.Insights -> InsightsScreen(viewModel = viewModel, onNavigateTo = onNavigate)
        Screen.Settings -> SettingsScreen(viewModel = viewModel, onNavigateTo = onNavigate, onPickBackup = onPickBackup)
        // Unreachable with the Guide off (no tab, and the saver never restores it).
        Screen.Guide -> guideNavState?.let { GuideTabRoute(navState = it, viewModel = viewModel) }
        else ->
            DashboardScreen(
                viewModel = viewModel,
                onPickPdf = onPickPdf,
                suppressCoachmark = suppressUploadCoachmark,
            )
    }
}

@Composable
private fun DetailContent(
    detail: Screen,
    viewModel: PayslipViewModel,
    onBack: () -> Unit,
    onOpenPdf: (pdfBytes: ByteArray, filename: String) -> Unit,
    onNavigateTo: (Screen) -> Unit,
) {
    when (detail) {
        Screen.PremiumFeatures ->
            com.payslipmax.pdfparser.ui.screens.PremiumFeaturesScreen(viewModel = viewModel, onNavigateTo = onNavigateTo, onBack = onBack)
        Screen.Representation ->
            com.payslipmax.pdfparser.ui.screens.RepresentationScreen(viewModel = viewModel, onBack = onBack)
        Screen.TaxPlanning ->
            com.payslipmax.pdfparser.ui.screens.TaxPlanningScreen(viewModel = viewModel, onBack = onBack)
        Screen.RetirementPlanning ->
            com.payslipmax.pdfparser.ui.screens.RetirementPlanningScreen(viewModel = viewModel, onBack = onBack)
        Screen.RetirementCalculators ->
            com.payslipmax.pdfparser.ui.screens.RetirementCalculatorsScreen(viewModel = viewModel, onBack = onBack)
        Screen.FAQ ->
            com.payslipmax.pdfparser.ui.screens.HelpLegalScreen(screen = Screen.FAQ, onBack = onBack)
        Screen.PrivacyPolicy ->
            com.payslipmax.pdfparser.ui.screens.HelpLegalScreen(screen = Screen.PrivacyPolicy, onBack = onBack)
        Screen.PayslipReplica ->
            com.payslipmax.pdfparser.ui.screens.PayslipReplicaDetailScreen(
                viewModel = viewModel,
                onBack = onBack,
                onOpenPdf = onOpenPdf,
                onNavigateTo = onNavigateTo,
            )
        Screen.HelpLegal ->
            com.payslipmax.pdfparser.ui.screens.HelpLegalScreen(screen = Screen.HelpLegal, onBack = onBack)
        Screen.PayAudit ->
            com.payslipmax.pdfparser.ui.screens.PayAuditScreen(viewModel = viewModel, onBack = onBack, onNavigateTo = onNavigateTo)
        Screen.GuideCard -> GuideCardRoute(viewModel = viewModel, onBack = onBack)
        // Tab roots are structurally unreachable here: onNavigate() routes them via switchTab(),
        // never push(), and AppNavStateSaver.restore() filters activeDetail to !isTabRoot. Handled
        // only so this `when` stays exhaustive against future Screen cases.
        Screen.Dashboard, Screen.History, Screen.Insights, Screen.Settings, Screen.Guide ->
            com.payslipmax.pdfparser.ui.screens.HelpLegalScreen(screen = Screen.HelpLegal, onBack = onBack)
    }
}
