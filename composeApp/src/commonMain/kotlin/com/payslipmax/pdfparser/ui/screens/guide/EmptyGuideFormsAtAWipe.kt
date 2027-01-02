package com.payslipmax.pdfparser.ui.screens.guide

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.payslipmax.pdfparser.repository.DataWiper
import kotlinx.coroutines.flow.drop
import org.koin.compose.koinInject

/** A wipe drops what was typed in the Guide and not saved, as a lock does (docs/Plan/17 P10). Nothing to do while the Guide is switched off. */
@Composable
internal fun EmptyGuideFormsAtAWipe(
    guideNavState: GuideNavState?,
    wiper: DataWiper = koinInject(),
) {
    LaunchedEffect(guideNavState, wiper) { wiper.wipes.drop(1).collect { guideNavState?.discardTransientForms() } }
}
