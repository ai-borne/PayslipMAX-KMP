package com.payslipmax.pdfparser.ui.components

import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.requestFocus
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * WHY: in production (1.6.2, both stores) the keyboard could not be closed on the TA/DA worksheet: the iOS number pad has no Return key
 * and nothing else cleared focus, so it covered the rest of the form. Losing focus is what closes the keyboard on both platforms, so a tap
 * on anything that is not itself interactive must clear focus — while a tap in the box being typed in, or on a button, must still do its
 * own job. The same form without the modifier is kept as the control: it shows the bug, so these tests can fail.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class KeyboardDismissTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    /**
     * A finger on a phone puts the window in touch mode; Robolectric's injected taps never do. Outside touch mode Android hands focus
     * straight back to the first focusable view after it is cleared (the D-pad rule), which would hide what a real tap does. The
     * framework's own switch is hidden, so it is reached by reflection — test-only.
     */
    private fun enterTouchMode() =
        composeRule.runOnUiThread {
            val viewRoot = View::class.java.getMethod("getViewRootImpl").invoke(composeRule.activity.window.decorView)
            viewRoot.javaClass.getDeclaredMethod("ensureTouchMode", Boolean::class.javaPrimitiveType).apply { isAccessible = true }.invoke(viewRoot, true)
        }

    private fun focusedForm(
        dismissOnTap: Boolean = true,
        onButtonClick: () -> Unit = {},
    ) {
        enterTouchMode()
        composeRule.setContent { KeyboardDismissForm(dismissOnTap, onButtonClick) }
        composeRule.onNodeWithTag(KeyboardDismissTags.FIELD).requestFocus()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(KeyboardDismissTags.FIELD).assertIsFocused()
    }

    private fun tap(tag: String) {
        composeRule.onNodeWithTag(tag).performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun withoutTheModifierATapOnEmptySpaceLeavesTheKeyboardUp() {
        focusedForm(dismissOnTap = false)
        tap(KeyboardDismissTags.BLANK)
        composeRule.onNodeWithTag(KeyboardDismissTags.FIELD).assertIsFocused()
    }

    @Test
    fun aTapOnEmptySpaceClosesTheKeyboard() {
        focusedForm()
        tap(KeyboardDismissTags.BLANK)
        composeRule.onNodeWithTag(KeyboardDismissTags.FIELD).assertIsNotFocused()
    }

    @Test
    fun aTapOnPlainTextClosesTheKeyboard() {
        focusedForm()
        tap(KeyboardDismissTags.LABEL)
        composeRule.onNodeWithTag(KeyboardDismissTags.FIELD).assertIsNotFocused()
    }

    @Test
    fun aTapInTheBoxBeingTypedInKeepsTheKeyboardUp() {
        focusedForm()
        tap(KeyboardDismissTags.FIELD)
        composeRule.onNodeWithTag(KeyboardDismissTags.FIELD).assertIsFocused()
    }

    @Test
    fun aButtonStillDoesItsJob() {
        var clicks = 0
        focusedForm(onButtonClick = { clicks++ })
        tap(KeyboardDismissTags.BUTTON)
        assertEquals(1, clicks, "the root's tap handler must not swallow a button's click")
    }
}
