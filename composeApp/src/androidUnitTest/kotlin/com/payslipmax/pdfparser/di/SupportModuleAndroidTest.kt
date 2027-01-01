package com.payslipmax.pdfparser.di

import com.payslipmax.pdfparser.billing.BillingManager
import com.payslipmax.pdfparser.billing.FakeBillingManager
import com.payslipmax.pdfparser.crypto.ContextHolder
import com.payslipmax.pdfparser.telemetry.InstallationIdManager
import com.payslipmax.pdfparser.testing.FakeInstallationIdStorage
import com.payslipmax.pdfparser.ui.support.EmailSender
import com.payslipmax.pdfparser.ui.support.IssueReporter
import org.junit.runner.RunWith
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBuild
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * On Android, `provideBillingManager()` answers with a throwaway fake until the app context is set. A support report or a purchase that
 * kept that fake would have no purchase ID, and no real store behind it, until the app restarts (docs/Plan/17 P3).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SupportModuleAndroidTest {
    private val purchaseId = "\$RCAnonymousID:0123456789abcdef0123456789abcdef"
    private val bodies = mutableListOf<String>()
    private val storage = FakeInstallationIdStorage()
    private val koin =
        koinApplication {
            modules(
                billingModule(),
                supportModule(),
                module {
                    single { InstallationIdManager(storage) }
                    single<EmailSender> { EmailSender { _, _, body -> bodies += body } }
                },
            )
        }.koin

    // The slot where provideBillingManager() keeps the real manager. Filled by reflection, because the real one needs the store's SDK.
    private val realManagerSlot =
        Class.forName("com.payslipmax.pdfparser.billing.BillingProvider_androidKt").getDeclaredField("cachedBillingManager").apply { isAccessible = true }

    @AfterTest
    fun tearDown() {
        realManagerSlot.set(null, null)
        ContextHolder.context = null
    }

    @Test
    fun aFakeHandedOutBeforeTheAppContextExistsIsNotKept() {
        val real = FakeBillingManager().apply { fakeAnonymousAppUserId = purchaseId }
        realManagerSlot.set(null, real)
        // Past this line provideBillingManager() no longer sees a test device, so it takes the same branches as on a phone.
        ShadowBuild.setFingerprint("phone")
        ShadowBuild.setHardware("phone")

        ContextHolder.context = null
        assertNotSame<BillingManager>(real, koin.get<BillingManager>(), "premise: no context, so a throwaway fake")
        koin.get<IssueReporter>().submitIssueReport("early")

        ContextHolder.context = RuntimeEnvironment.getApplication()
        assertSame<BillingManager>(real, koin.get<BillingManager>())
        assertSame(koin.get<BillingManager>(), koin.get<BillingManager>(), "purchases and the report get the one real manager")
        koin.get<IssueReporter>().submitIssueReport("later")

        assertEquals(listOf(false, true), bodies.map { it.contains("Purchase ID: $purchaseId") })
    }

    // Why: built when Settings opens, sent later. Nothing may be read, or an ID created, before the user presses Send.
    @Test
    fun buildingTheReporterDoesNotReadTheInstallationId() {
        val reporter = koin.get<IssueReporter>()
        assertEquals(null, storage.getInstallationId())
        storage.saveInstallationId("PMX-LATER1")

        reporter.submitIssueReport("x")

        assertTrue(bodies.single().contains("Installation ID: PMX-LATER1"))
    }
}
