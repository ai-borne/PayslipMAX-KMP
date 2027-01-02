package com.payslipmax.pdfparser

import androidx.compose.runtime.Composable
import com.payslipmax.pdfparser.nav.TabScrollMemory
import com.payslipmax.pdfparser.ui.PayslipViewModel
import com.payslipmax.pdfparser.ui.screens.DashboardScreen
import com.payslipmax.pdfparser.ui.screens.HistoryScreen
import com.payslipmax.pdfparser.ui.screens.InsightsScreen
import com.payslipmax.pdfparser.ui.screens.SettingsScreen
import com.payslipmax.pdfparser.ui.screens.guide.GuideNavState
import com.payslipmax.pdfparser.ui.screens.guide.GuideTabRoute

/** Draws the chosen bottom tab and hands it its own place from [scrolls]. */
@Composable
internal fun TabRootContent(
    tab: Screen,
    guideNavState: GuideNavState?,
    viewModel: PayslipViewModel,
    scrolls: TabScrollMemory,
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
                onOpenPayslipDetail = { onNavigate(Screen.PayslipReplica) },
                listState = scrolls.history,
            )
        Screen.Insights -> InsightsScreen(viewModel = viewModel, onNavigateTo = onNavigate, listState = scrolls.insights)
        Screen.Settings -> SettingsScreen(viewModel = viewModel, onNavigateTo = onNavigate, onPickBackup = onPickBackup, scrollState = scrolls.settings)
        // Unreachable with the Guide off (no tab, and the saver never restores it).
        Screen.Guide -> guideNavState?.let { GuideTabRoute(navState = it, viewModel = viewModel) }
        else ->
            DashboardScreen(
                viewModel = viewModel,
                onPickPdf = onPickPdf,
                suppressCoachmark = suppressUploadCoachmark,
                scrollState = scrolls.dashboard,
            )
    }
}
