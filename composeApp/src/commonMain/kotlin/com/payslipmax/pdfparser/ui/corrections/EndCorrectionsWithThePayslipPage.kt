package com.payslipmax.pdfparser.ui.corrections

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.payslipmax.pdfparser.Screen
import com.payslipmax.pdfparser.nav.AppNavState
import org.koin.compose.koinInject

/**
 * Drops unsaved corrections once the payslip page is no longer among the open pages. The page itself cannot tell: a dark-mode switch takes it
 * off the screen too, but the rebuilt app gets its open pages back, while an app opened afresh starts without any. `App` calls this above the
 * lock screen, so edits that wait behind a PIN are kept, and not drawn.
 */
@Composable
fun EndCorrectionsWithThePayslipPage(
    navState: AppNavState,
    corrections: CorrectionSessionViewModel = koinInject(),
) {
    val isPageOpen = Screen.PayslipReplica in navState.detailStack
    LaunchedEffect(isPageOpen) { if (!isPageOpen) corrections.leave() }
}
