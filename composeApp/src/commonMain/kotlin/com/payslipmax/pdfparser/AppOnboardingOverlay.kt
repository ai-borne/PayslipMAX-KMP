package com.payslipmax.pdfparser

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.payslipmax.pdfparser.nav.AppNavState
import com.payslipmax.pdfparser.nav.TabScrollMemory
import com.payslipmax.pdfparser.onboarding.OnboardingManager
import com.payslipmax.pdfparser.ui.PayslipViewModel
import com.payslipmax.pdfparser.ui.screens.OnboardingScreen
import com.payslipmax.pdfparser.ui.screens.guide.GuideNavState

/**
 * Renders [MainScaffold] with the onboarding carousel as a translucent-scrim overlay on top of it
 * (not a mutually exclusive branch) — this way a first-time user sees the real Dashboard dimly
 * through the scrim behind the onboarding card, for spatial orientation, rather than a blank gate.
 */
@Composable
internal fun MainContentWithOnboarding(
    navState: AppNavState,
    guideNavState: GuideNavState?,
    viewModel: PayslipViewModel,
    onPickPdf: (onResult: (ByteArray, String) -> Unit) -> Unit,
    onOpenPdf: (pdfBytes: ByteArray, filename: String) -> Unit,
    onPickBackup: (onResult: (String) -> Unit) -> Unit,
    nativeDetailNavigator: ((Screen) -> Unit)?,
    tabScrolls: TabScrollMemory,
    onboardingManager: OnboardingManager,
) {
    var showOnboarding by remember { mutableStateOf(onboardingManager.shouldShowOnboarding()) }

    Box(modifier = Modifier.fillMaxSize()) {
        MainScaffold(
            navState = navState,
            guideNavState = guideNavState,
            viewModel = viewModel,
            onPickPdf = onPickPdf,
            onOpenPdf = onOpenPdf,
            onPickBackup = onPickBackup,
            nativeDetailNavigator = nativeDetailNavigator,
            tabScrolls = tabScrolls,
            suppressUploadCoachmark = showOnboarding,
        )
        if (showOnboarding) {
            OnboardingScreen(
                onFinished = {
                    showOnboarding = false
                    onboardingManager.onOnboardingCompleted()
                },
                onNavigateToFaq = {
                    showOnboarding = false
                    nativeDetailNavigator?.invoke(Screen.FAQ) ?: navState.push(Screen.FAQ)
                },
            )
        }
    }
}
