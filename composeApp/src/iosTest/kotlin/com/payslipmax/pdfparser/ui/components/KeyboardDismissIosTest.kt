package com.payslipmax.pdfparser.ui.components

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * WHY: the bug was seen first on the iPhone, where the number pad has no Return key — so the fix is proved on Kotlin/Native's Compose
 * too, not only on the JVM. Same cases as the Android `KeyboardDismissTest`, on the same shared form.
 */
@OptIn(ExperimentalTestApi::class)
class KeyboardDismissIosTest {
    private fun check(
        dismissOnTap: Boolean,
        tapTag: String,
        fieldFocusedAfter: Boolean,
    ) = runComposeUiTest {
        setContent { KeyboardDismissForm(dismissOnTap) }
        onNodeWithTag(KeyboardDismissTags.FIELD).requestFocus()
        waitForIdle()
        onNodeWithTag(KeyboardDismissTags.FIELD).assertIsFocused()

        onNodeWithTag(tapTag).performClick()
        waitForIdle()

        val field = onNodeWithTag(KeyboardDismissTags.FIELD)
        if (fieldFocusedAfter) field.assertIsFocused() else field.assertIsNotFocused()
    }

    @Test
    fun withoutTheModifierATapOnEmptySpaceLeavesTheKeyboardUp() = check(false, KeyboardDismissTags.BLANK, fieldFocusedAfter = true)

    @Test
    fun aTapOnEmptySpaceClosesTheKeyboard() = check(true, KeyboardDismissTags.BLANK, fieldFocusedAfter = false)

    @Test
    fun aTapOnPlainTextClosesTheKeyboard() = check(true, KeyboardDismissTags.LABEL, fieldFocusedAfter = false)

    @Test
    fun aTapInTheBoxBeingTypedInKeepsTheKeyboardUp() = check(true, KeyboardDismissTags.FIELD, fieldFocusedAfter = true)

    @Test
    fun aButtonStillDoesItsJob() {
        runComposeUiTest {
            var clicks = 0
            setContent { KeyboardDismissForm(dismissOnTap = true, onButtonClick = { clicks++ }) }
            onNodeWithTag(KeyboardDismissTags.FIELD).requestFocus()
            waitForIdle()
            onNodeWithTag(KeyboardDismissTags.BUTTON).performClick()
            waitForIdle()
            assertEquals(1, clicks, "the root's tap handler must not swallow a button's click")
        }
    }
}
