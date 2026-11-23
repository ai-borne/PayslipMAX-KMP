package com.payslipmax.pdfparser.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType

/** Test tags of [KeyboardDismissForm], shared by the Android (Robolectric) and iOS keyboard-dismiss tests. */
internal object KeyboardDismissTags {
    const val FIELD = "number-field"
    const val LABEL = "label"
    const val BUTTON = "button"
    const val BLANK = "blank"
    const val LABEL_TEXT = "Basic pay"
    const val BUTTON_TEXT = "Save"
}

/**
 * The TA/DA worksheet in miniature: a number box (the iOS number pad has no Return key, so nothing in the box can close it), a plain
 * label, a button and empty space. [dismissOnTap] false is the production bug before the fix.
 */
@Composable
internal fun KeyboardDismissForm(
    dismissOnTap: Boolean,
    onButtonClick: () -> Unit = {},
) {
    var value by remember { mutableStateOf("149000") }
    val root = if (dismissOnTap) Modifier.fillMaxSize().dismissKeyboardOnTapOutside() else Modifier.fillMaxSize()
    Column(root) {
        Text(KeyboardDismissTags.LABEL_TEXT, Modifier.testTag(KeyboardDismissTags.LABEL))
        OutlinedTextField(
            value = value,
            onValueChange = { value = it },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().testTag(KeyboardDismissTags.FIELD),
        )
        Button(onClick = onButtonClick, modifier = Modifier.testTag(KeyboardDismissTags.BUTTON)) { Text(KeyboardDismissTags.BUTTON_TEXT) }
        Column(Modifier.fillMaxWidth().weight(1f).testTag(KeyboardDismissTags.BLANK)) {}
    }
}
