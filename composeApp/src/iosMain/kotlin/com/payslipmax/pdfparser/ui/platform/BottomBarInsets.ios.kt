package com.payslipmax.pdfparser.ui.platform

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

/** How much of the home-indicator safe area the tab bar gives back: 34pt -> 14pt kept below the labels (bar 114pt -> 94pt). */
internal val IOS_TAB_BAR_INSET_TRIM = 20.dp

@Composable
actual fun bottomBarWindowInsets(): WindowInsets =
    NavigationBarDefaults.windowInsets.exclude(WindowInsets(bottom = IOS_TAB_BAR_INSET_TRIM))
