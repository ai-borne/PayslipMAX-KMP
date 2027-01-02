package com.payslipmax.pdfparser.ui.screens

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import com.payslipmax.pdfparser.crypto.ContextHolder
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.testing.FakeBillingManager
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.WithTestKoin
import com.payslipmax.pdfparser.testing.backupViewModelTestModule
import com.payslipmax.pdfparser.testing.modelDownloadTestModule
import com.payslipmax.pdfparser.testing.preferencesTestModule
import com.payslipmax.pdfparser.testing.supportTestModules
import com.payslipmax.pdfparser.ui.PayslipViewModel
import com.payslipmax.pdfparser.ui.datatools.dataToolsTestModule
import com.payslipmax.pdfparser.ui.premium.premiumTestModule
import com.payslipmax.pdfparser.ui.testPayslipViewModel
import com.payslipmax.pdfparser.ui.theme.AppStringsSupport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The whole path from the Settings row to the email (docs/Plan/17 P3): the row, the dialog, and what is handed to the mail app.
 * Everything in that email leaves the phone, so the path is checked end to end, not only the functions that build the text.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReportIssueFromSettingsUiTest {
    private data class SentEmail(
        val to: String,
        val subject: String,
        val body: String,
    )

    private val testDispatcher = StandardTestDispatcher()
    private val sent = mutableListOf<SentEmail>()
    private val billing = FakeBillingManager()
    private lateinit var viewModel: PayslipViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        ContextHolder.context = RuntimeEnvironment.getApplication()
        val dao = FakePayslipDao()
        viewModel =
            testPayslipViewModel(PayslipRepository(dao, FakePdfParser(), testDispatcher), AppSettingsStore(dao))
        testDispatcher.scheduler.runCurrent()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
        ContextHolder.context = null
    }

    private fun ComposeUiTest.showSettings() {
        val support = supportTestModules(emailSender = { to, subject, body -> sent += SentEmail(to, subject, body) }, billingManager = billing)
        setContent { WithTestKoin(preferencesTestModule(), modelDownloadTestModule(), dataToolsTestModule(), premiumTestModule(), backupViewModelTestModule(testDispatcher), *support) { SettingsScreen(viewModel = viewModel, onNavigateTo = {}) } }
        testDispatcher.scheduler.runCurrent()
    }

    private fun ComposeUiTest.openReportAndType(text: String) {
        onNodeWithText(AppStringsSupport.settingsReportIssueTitle).performScrollTo().performClick()
        onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextInput(text)
    }

    private fun ComposeUiTest.pressSend() {
        onNodeWithText(AppStringsSupport.reportIssueSendBtn).performClick()
        waitForIdle()
    }

    private fun installVersion(versionName: String) {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app.packageManager).getInternalMutablePackageInfo(app.packageName).versionName = versionName
    }

    @Test
    fun theSettingsRowSendsExactlyOneCleanedEmailToSupport() =
        runComposeUiTest {
            showSettings()
            openReportAndType("Import fails for PAN ABCDE1234F, account 123456789012, me@unit.mil")
            assertTrue(sent.isEmpty(), "nothing leaves the phone before Send is pressed")
            pressSend()

            val email = sent.single()
            assertEquals(AppStringsSupport.supportEmail, email.to)
            assertTrue(email.body.contains("Import fails for PAN"))
            for (typed in listOf("ABCDE1234F", "123456789012", "me@unit.mil")) {
                assertFalse((email.subject + email.body).contains(typed), "what the user typed must be cleaned before it is sent")
            }
            onNodeWithText(AppStringsSupport.reportIssueSendBtn).assertDoesNotExist()
        }

    // Why: RevenueCat can learn the purchase ID after Settings was opened. Values kept from that moment would send support an old ID, or none.
    @Test
    fun theReportCarriesTheValuesOfTheMomentSendIsPressed() =
        runComposeUiTest {
            installVersion("1.0.0")
            showSettings()
            openReportAndType("Premium not working")
            installVersion("9.9.9")
            val lateId = "\$RCAnonymousID:0123456789abcdef0123456789abcdef"
            billing.fakeAnonymousAppUserId = lateId
            pressSend()

            val email = sent.single()
            assertTrue(email.body.contains("Purchase ID: $lateId"))
            assertTrue(email.body.contains("App: 9.9.9"))
            assertTrue(email.subject.contains("v9.9.9"))
            assertFalse(email.subject.contains(lateId), "the purchase ID belongs in the body only")
        }

    // Why: support asks the user to read out the ID at the bottom of Settings and looks for it in the inbox.
    @Test
    fun theInstallationIdAtTheBottomOfSettingsIsTheOneInTheEmail() =
        runComposeUiTest {
            showSettings()
            val footer = onNode(hasText(AppStringsSupport.installationIdPrefix, substring = true)).fetchSemanticsNode()
            val shown = footer.config.getOrNull(SemanticsProperties.Text)!!.single().text.removePrefix(AppStringsSupport.installationIdPrefix)
            openReportAndType("x")
            pressSend()

            assertTrue(shown.startsWith("PMX-"))
            assertTrue(sent.single().subject.contains(shown))
            assertTrue(sent.single().body.contains("Installation ID: $shown"))
        }
}
