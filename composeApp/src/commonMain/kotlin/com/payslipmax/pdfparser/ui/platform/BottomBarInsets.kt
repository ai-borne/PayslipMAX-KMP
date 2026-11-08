package com.payslipmax.pdfparser.ui.platform

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable

/**
 * The system inset the app's tab bar pads below its items. Android keeps Material's default; iOS trims
 * part of the 34pt home-indicator strip, which otherwise leaves the bar ~30pt taller than on Android.
 * The bar's look and item layout stay in shared code; only this padding differs per platform.
 */
@Composable
expect fun bottomBarWindowInsets(): WindowInsets
