package com.payslipmax.pdfparser.ui.components

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * WHY: `dismissKeyboardOnTapOutside` is the one way the keyboard is put away by a tap (the TA/DA worksheet bug, 1.6.2), and it only works
 * where it is applied. A tap reaches a Compose root and nothing beyond it: every iOS view controller is its own tree, and every dialog
 * or bottom sheet is its own window on both platforms. So it must sit on both roots, and on every popup that holds a text box — a new
 * dialog with a box but without it would bring the bug back for that dialog alone. `KeyboardDismissTest` and its iOS twin prove what
 * the modifier does; this proves where it is.
 */
class KeyboardDismissWiringContractTest {
    private val main = File("src/commonMain/kotlin/com/payslipmax/pdfparser")
    private val modifier = ".dismissKeyboardOnTapOutside()"

    private fun withoutComments(file: File): String = file.readText().replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), "").lines().joinToString("\n") { it.substringBefore("//") }

    private val popup = Regex("""\b(AlertDialog|ModalBottomSheet|Dialog)\(""")
    private val textBox = Regex("""\b(OutlinedTextField|TextField|BasicTextField|OutlinedSecureTextField)\(""")

    @Test
    fun androidsRootAndTheIosRootTreeCloseTheKeyboardOnATapOutside() {
        val app = withoutComments(File(main, "App.kt"))
        assertTrue(
            Regex("""Scaffold\(.*?Column\(modifier = [^\n]*\Q$modifier\E""", RegexOption.DOT_MATCHES_ALL).containsMatchIn(app),
            "MainScaffold's content column holds every Android screen and the iOS tab root; it must carry $modifier",
        )
    }

    @Test
    fun everyIosViewControllerClosesTheKeyboardOnATapOutside() {
        val host = withoutComments(File("src/iosMain/kotlin/com/payslipmax/pdfparser/MainViewController.kt"))
        assertTrue(
            Regex("""fun themedViewController.*?Surface\(modifier = [^\n]*\Q$modifier\E""", RegexOption.DOT_MATCHES_ALL).containsMatchIn(host),
            "themedViewController builds every iOS view controller (each pushed detail is its own tree); its Surface must carry $modifier",
        )
    }

    @Test
    fun everyPopupThatHoldsATextBoxClosesTheKeyboardOnATapOutside() {
        val sameFile =
            main.walkTopDown().filter { it.extension == "kt" }.map { it to withoutComments(it) }
                .filter { (_, src) -> popup.containsMatchIn(src) && textBox.containsMatchIn(src) }.toList()
        // The box lives in another file than the popup that hosts it: BackupRestoreComponents' password, UnlockPdfStep's password.
        val hostedElsewhere = listOf("ui/screens/BackupRestoreSheet.kt", "ui/screens/importflow/ImportPayslipDialog.kt").map { File(main, it).let { f -> f to withoutComments(f) } }
        val popups = sameFile + hostedElsewhere

        assertTrue(sameFile.size >= 7, "the scan found the dialogs with a text box (found ${sameFile.map { it.first.name }})")
        val missing = popups.filterNot { (_, src) -> src.contains(modifier) }.map { it.first.name }
        assertTrue(missing.isEmpty(), "these popups hold a text box but never apply $modifier: $missing")
    }
}
