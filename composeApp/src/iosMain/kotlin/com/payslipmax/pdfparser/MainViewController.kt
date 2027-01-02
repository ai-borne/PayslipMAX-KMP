package com.payslipmax.pdfparser

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeUIViewController
import com.payslipmax.pdfparser.di.appKoinModules
import com.payslipmax.pdfparser.logging.Logger
import com.payslipmax.pdfparser.nav.AppNavState
import com.payslipmax.pdfparser.nav.NavBridge
import com.payslipmax.pdfparser.repository.OpenedPdfCopies
import com.payslipmax.pdfparser.repository.PrivateCopies
import com.payslipmax.pdfparser.ui.PayslipViewModel
import com.payslipmax.pdfparser.ui.components.dismissKeyboardOnTapOutside
import com.payslipmax.pdfparser.ui.corrections.CorrectionSessionViewModel
import com.payslipmax.pdfparser.ui.screens.HelpLegalScreen
import com.payslipmax.pdfparser.ui.screens.PayAuditScreen
import com.payslipmax.pdfparser.ui.screens.PayslipReplicaDetailScreen
import com.payslipmax.pdfparser.ui.screens.PremiumFeaturesScreen
import com.payslipmax.pdfparser.ui.screens.RepresentationScreen
import com.payslipmax.pdfparser.ui.screens.RetirementCalculatorsScreen
import com.payslipmax.pdfparser.ui.screens.RetirementPlanningScreen
import com.payslipmax.pdfparser.ui.screens.TaxPlanningScreen
import com.payslipmax.pdfparser.ui.screens.guide.GuideCardRoute
import com.payslipmax.pdfparser.ui.settings.PreferencesViewModel
import com.payslipmax.pdfparser.ui.settings.PreferredTheme
import org.koin.core.context.startKoin
import org.koin.mp.KoinPlatformTools
import platform.UIKit.UIViewController

private fun ensureKoin() {
    if (KoinPlatformTools.defaultContext().getOrNull() == null) {
        startKoin { modules(appKoinModules()) }
        // Every private copy a killed process left in the temporary directory, an open preview's too, is cleared once per launch (docs/Plan/17 P10).
        KoinPlatformTools.defaultContext().get().get<PrivateCopies>().clear()
    }
}

/**
 * Kotlin side of the iOS native back-navigation bridge (Phase 4). Owns the shared
 * [PayslipViewModel], [AppNavState] and [NavBridge], and hands Swift:
 *  - [rootViewController]: the tab-root Compose tree (Scaffold + bottom bar + current tab),
 *    with detail navigation routed to the native stack via [NavBridge.navigateToDetail].
 *  - [detailViewController]: a thin `ComposeUIViewController` per pushed detail screen, reusing
 *    the existing screen composables unchanged (they already take a plain `onBack`).
 *  - [onNativeStackObserved]: called by the Swift `UINavigationControllerDelegate` after every native
 *    push or pop (including an edge-swipe) so [AppNavState] stays in sync without re-triggering a pop.
 *
 * @param showPdf Swift closure that shows the PDF at a path in QuickLook and says once when it has closed, or could not open.
 * @param pushScreen Swift closure that pushes the native VC for a [Screen] name.
 * @param requestPop Swift closure that pops the top native VC.
 */
class IosNavHost(
    private val onPickPdf: (onResult: (ByteArray, String) -> Unit) -> Unit,
    private val showPdf: (path: String, onClosed: () -> Unit) -> Unit,
    private val onPickBackup: (onResult: (String) -> Unit) -> Unit,
    pushScreen: (screenName: String) -> Unit,
    requestPop: () -> Unit,
) {
    // First: building it applies a stored telemetry opt-out. Shared by every screen tree below, so none starts in the wrong theme.
    private val preferences: PreferencesViewModel =
        KoinPlatformTools.defaultContext().get().get()
    private val viewModel: PayslipViewModel =
        KoinPlatformTools.defaultContext().get().get()
    private val corrections: CorrectionSessionViewModel =
        KoinPlatformTools.defaultContext().get().get()
    private val openedPdfs: OpenedPdfCopies =
        KoinPlatformTools.defaultContext().get().get()

    /** View Original: QuickLook reads a private copy, which goes as soon as the preview has closed. */
    private val onOpenPdf: (ByteArray, String) -> Unit = { bytes, name ->
        openedPdfs.add(bytes, name)
            .onSuccess { path -> showPdf(path) { openedPdfs.remove(path) } }
            .onFailure { Logger.e("IosNavHost", "Opening the PDF viewer failed: ${it::class.simpleName}") }
    }
    private val navState = AppNavState()
    private val bridge =
        NavBridge(
            navState = navState,
            isLocked = { viewModel.uiState.value.isAppLocked },
            pushToNative = { screen -> pushScreen(screen.name) },
            popFromNative = requestPop,
        )

    // Backs the edge-swipe gate (Phase 5, Swift side): true while the pushed detail screen has an
    // unsaved sub-state (mid-edit) that the two-step back path must not let a native swipe bypass.
    // Representation's `selectedDraft` is genuinely screen-local (not promoted into PayslipUiState,
    // which would violate SSOT the other way), so it reports itself via a per-push callback instead.
    private var activeDetailHasUnsavedState: () -> Boolean = { false }

    fun rootViewController(): UIViewController =
        // App() themes itself internally (required for Android, which calls App() directly), so the
        // wrapper's theme is redundant-but-harmless here — the point is that ALL iOS VCs go through
        // one themed factory, leaving no un-themed path to create by accident.
        themedViewController {
            App(
                viewModel = viewModel,
                onPickPdf = onPickPdf,
                onOpenPdf = onOpenPdf,
                onPickBackup = onPickBackup,
                navState = navState,
                nativeDetailNavigator = { screen -> bridge.navigateToDetail(screen) },
            )
        }

    fun detailViewController(screenName: String): UIViewController {
        val onBack = { bridge.requestPop() }
        // Reset before each push so a stale flag from the previous detail screen can never leak in.
        activeDetailHasUnsavedState = { false }
        return themedViewController {
            when (Screen.valueOf(screenName)) {
                Screen.PremiumFeatures ->
                    PremiumFeaturesScreen(
                        viewModel = viewModel,
                        onNavigateTo = { screen -> bridge.navigateToDetail(screen) },
                        onBack = onBack,
                    )
                Screen.Representation ->
                    RepresentationScreen(
                        viewModel = viewModel,
                        onBack = onBack,
                        onUnsavedStateChanged = { unsaved -> activeDetailHasUnsavedState = { unsaved } },
                    )
                Screen.TaxPlanning -> TaxPlanningScreen(viewModel = viewModel, onBack = onBack)
                Screen.RetirementPlanning -> RetirementPlanningScreen(viewModel = viewModel, onBack = onBack)
                Screen.RetirementCalculators -> RetirementCalculatorsScreen(viewModel = viewModel, onBack = onBack)
                Screen.FAQ -> HelpLegalScreen(screen = Screen.FAQ, onBack = onBack)
                Screen.PrivacyPolicy -> HelpLegalScreen(screen = Screen.PrivacyPolicy, onBack = onBack)
                Screen.PayslipReplica ->
                    PayslipReplicaDetailScreen(
                        viewModel = viewModel,
                        onBack = onBack,
                        onOpenPdf = onOpenPdf,
                        onNavigateTo = { screen -> bridge.navigateToDetail(screen) },
                    )
                Screen.HelpLegal -> HelpLegalScreen(screen = Screen.HelpLegal, onBack = onBack)
                Screen.GuideCard -> GuideCardRoute(viewModel = viewModel, onBack = onBack)
                Screen.PayAudit -> PayAuditScreen(viewModel = viewModel, onBack = onBack, onNavigateTo = { screen -> bridge.navigateToDetail(screen) })
                // Tab roots are structurally unreachable here: onNavigate() routes them via
                // switchTab(), never push()/nativeDetailNavigator, and AppNavStateSaver.restore()
                // filters activeDetail to !isTabRoot. Handled only so this `when` stays exhaustive
                // against future Screen cases.
                Screen.Dashboard, Screen.History, Screen.Insights, Screen.Settings, Screen.Guide ->
                    HelpLegalScreen(screen = Screen.HelpLegal, onBack = onBack)
            }
        }
    }

    /**
     * Called by Swift's `gestureRecognizerShouldBegin` to gate the edge-swipe while mid-edit. A payslip edit is checked directly,
     * not through the per-push flag: the payslip can push Retirement Calculators, and that push resets the flag, so after Back the
     * payslip's edit would no longer block the swipe. Only the payslip view can start edit mode.
     */
    fun hasActiveUnsavedSubState(): Boolean = activeDetailHasUnsavedState() || corrections.uiState.value.session?.isEditing == true

    /**
     * The single approved way to host Compose in a `UIViewController` on iOS: every VC is its own
     * independent Compose tree that does NOT inherit any provider (theme, etc.) from another VC, so
     * this factory applies [PreferredTheme] centrally. Routing all VC creation through here makes an
     * un-themed screen — the Phase 4 regression where pushed detail screens rendered in the default
     * light theme — impossible to introduce by forgetting a wrapper. Enforced by the structural
     * guard in `check_tech_debt_limits.py` (no bare `ComposeUIViewController` elsewhere in iosMain).
     */
    private fun themedViewController(content: @Composable () -> Unit): UIViewController =
        ComposeUIViewController {
            PreferredTheme(preferences) {
                // Mirror Android's App Scaffold host: a Surface establishes both the themed background
                // and the LocalContentColor baseline. Without it, content that inherits the content
                // color (e.g. the ScreenBackHeader back arrow) falls back to Compose's default
                // near-black and disappears in dark mode — a standalone VC has no Scaffold ancestor.
                Surface(modifier = Modifier.fillMaxSize().dismissKeyboardOnTapOutside(), color = MaterialTheme.colorScheme.background) {
                    content()
                }
            }
        }

    /** Called by the Swift nav delegate after every native show, with the number of details above the tab root. */
    fun onNativeStackObserved(detailCount: Int) {
        bridge.onNativeStackObserved(detailCount)
    }
}

/** Factory Swift calls to build the nav host, initializing Koin on first use. */
fun createNavHost(
    onPickPdf: (onResult: (ByteArray, String) -> Unit) -> Unit,
    showPdf: (path: String, onClosed: () -> Unit) -> Unit,
    onPickBackup: (onResult: (String) -> Unit) -> Unit,
    pushScreen: (screenName: String) -> Unit,
    requestPop: () -> Unit,
): IosNavHost {
    ensureKoin()
    return IosNavHost(onPickPdf, showPdf, onPickBackup, pushScreen, requestPop)
}
