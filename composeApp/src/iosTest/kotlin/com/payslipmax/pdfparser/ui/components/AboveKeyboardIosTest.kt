package com.payslipmax.pdfparser.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalPlatformWindowInsets
import androidx.compose.ui.platform.PlatformInsets
import androidx.compose.ui.platform.PlatformWindowInsets
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.payslipmax.pdfparser.Screen
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * WHY: on the iPhone every Part II form and search showed a blank band, as tall as the tab bar, between the content and the keyboard
 * (2026-12-13). On iOS `imePadding()` cannot see the tab bar's padding that the root `Scaffold` column consumes, so it added the whole
 * keyboard on top of it. The Pixel never showed it, and the JVM tests cannot catch it, so it is pinned here on Kotlin/Native: in the
 * app's own root shape (Scaffold + tab bar + a column that consumes the bar's padding), a list with [aboveKeyboard] must end exactly at
 * the keyboard's top, with no gap and no overlap.
 */
@OptIn(ExperimentalTestApi::class, InternalComposeUiApi::class)
class AboveKeyboardIosTest {
    private val screenHeight = 844
    private val keyboardHeight = 328

    @Test
    fun aListInsideTheTabRootEndsAtTheKeyboardsTopWithNoBlankBand() =
        runComposeUiTest {
            val keyboard = mutableIntStateOf(0)
            val iPhone =
                object : PlatformWindowInsets {
                    override val ime: PlatformInsets get() = PlatformInsets(getBottom = { keyboard.intValue })
                    override val navigationBars: PlatformInsets get() = PlatformInsets(bottom = 34)
                    override val systemBars: PlatformInsets get() = PlatformInsets(top = 47, bottom = 34)
                    override val statusBars: PlatformInsets get() = PlatformInsets(top = 47)
                }
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f), LocalPlatformWindowInsets provides iPhone) {
                    Box(Modifier.requiredSize(390.dp, screenHeight.dp).testTag("screen")) {
                        Scaffold(bottomBar = { AppBottomBar(Screen.Guide, {}, showGuide = true) }) { padding ->
                            Column(Modifier.padding(padding).consumeWindowInsets(padding)) {
                                Box(Modifier.weight(1f)) {
                                    LazyColumn(Modifier.fillMaxSize().aboveKeyboard().testTag("list")) { item { Text("field") } }
                                }
                            }
                        }
                    }
                }
            }

            keyboard.intValue = keyboardHeight
            waitForIdle()

            val keyboardTop = onNodeWithTag("screen").getUnclippedBoundsInRoot().bottom - keyboardHeight.dp
            val listFoot = onNodeWithTag("list").getUnclippedBoundsInRoot().bottom
            assertEquals(keyboardTop, listFoot, "the list must end at the keyboard's top, not a tab bar's height above it")
        }
}
