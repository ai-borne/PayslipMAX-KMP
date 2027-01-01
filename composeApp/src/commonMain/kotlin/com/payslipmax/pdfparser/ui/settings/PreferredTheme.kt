package com.payslipmax.pdfparser.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.payslipmax.pdfparser.ui.theme.PDFParserTheme
import com.payslipmax.pdfparser.ui.theme.resolveDarkTheme
import org.koin.compose.koinInject

/** [PDFParserTheme] in the theme the officer chose. Every Compose tree starts with it: `App`, and each pushed screen on iOS. */
@Composable
fun PreferredTheme(
    preferences: PreferencesViewModel = koinInject(),
    content: @Composable () -> Unit,
) {
    val state by preferences.uiState.collectAsState()
    PDFParserTheme(darkTheme = resolveDarkTheme(state.appTheme), content = content)
}
