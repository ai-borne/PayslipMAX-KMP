package com.payslipmax.pdfparser.ui.components

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager

/*
 * The one place that keeps a typed field above the keyboard, for every Part II form and search (Phase 8 item 3). On a phone the keyboard
 * overlays the window, so nothing made room for it and it covered the field being typed in. Two parts, both needed (Pixel walk, 2026-11-02):
 * the list gives up the keyboard's height at its foot ([aboveKeyboard]), and a field that takes focus scrolls into the space that is left
 * ([scrollToWhenFocused]). The second is what the keyboard's Next key needs: it moves focus with the keyboard already up, and Compose does
 * not scroll the new field into view by itself.
 */

/**
 * On a scrolling list: leaves room for the keyboard so the last field can be scrolled clear of it. The app's `Scaffold` already consumed
 * the bottom bar's inset, so only what the keyboard adds beyond the bar is taken. Zero while the keyboard is away.
 *
 * Deliberately not `imePadding()`: on iOS (Compose Multiplatform 1.10, skiko) that one is an older modifier that cannot see what
 * `consumeWindowInsets` consumed, so it added the full keyboard on top of the tab bar's padding and left a bar-high blank band above the
 * keyboard (iPhone, 2026-12-13). The common `windowInsetsPadding` honours consumption on both platforms.
 */
@Composable
fun Modifier.aboveKeyboard(): Modifier = windowInsetsPadding(WindowInsets.ime)

/**
 * On a text field inside a scrolling list: when it takes focus, and again while the keyboard's height changes (it grows over a few frames),
 * it is scrolled into view. A field that is not focused is left alone.
 */
@Composable
fun Modifier.scrollToWhenFocused(): Modifier {
    val requester = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(focused, keyboard) { if (focused) requester.bringIntoView() }
    return this.bringIntoViewRequester(requester).onFocusChanged { focused = it.isFocused }
}

/**
 * The one way the keyboard is put away by tapping outside the box being typed in, on both platforms. The iOS number pad has no Return
 * key, so without this nothing could close it (the TA/DA worksheet in 1.6.2). Clearing focus is what closes the keyboard. Only a tap that
 * nothing else took counts: the box itself, buttons and chips consume theirs and keep working, and a scroll is not a tap. Put it once on
 * each Compose root and on each sheet or dialog that holds a text box (they are separate windows the root's tap never reaches).
 */
@Composable
fun Modifier.dismissKeyboardOnTapOutside(): Modifier {
    val focusManager = LocalFocusManager.current
    return pointerInput(focusManager) { detectTapGestures(onTap = { focusManager.clearFocus() }) }
}
