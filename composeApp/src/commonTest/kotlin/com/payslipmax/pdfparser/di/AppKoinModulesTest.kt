package com.payslipmax.pdfparser.di

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.billing.BillingManager
import com.payslipmax.pdfparser.billing.BillingSource
import com.payslipmax.pdfparser.crypto.Secret
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.guide.GuideRepository
import com.payslipmax.pdfparser.onboarding.OnboardingManager
import com.payslipmax.pdfparser.parser.PdfParser
import com.payslipmax.pdfparser.part2.data.Part2Dao
import com.payslipmax.pdfparser.part2.data.Part2EntryEntity
import com.payslipmax.pdfparser.part2.space.FreeSpaceReader
import com.payslipmax.pdfparser.repository.BackupFailureEvent
import com.payslipmax.pdfparser.repository.BackupOp
import com.payslipmax.pdfparser.repository.BackupStorageFullException
import com.payslipmax.pdfparser.repository.BackupTelemetry
import com.payslipmax.pdfparser.repository.CardImageShare
import com.payslipmax.pdfparser.repository.FileCardImageShare
import com.payslipmax.pdfparser.repository.FinancialIntelligenceRepository
import com.payslipmax.pdfparser.repository.PayslipBackupService
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.telemetry.CrashReporter
import com.payslipmax.pdfparser.telemetry.InstallationIdManager
import com.payslipmax.pdfparser.testing.FakeBackupFiles
import com.payslipmax.pdfparser.testing.FakeBillingManager
import com.payslipmax.pdfparser.testing.FakeFreeSpaceReader
import com.payslipmax.pdfparser.testing.FakeOnboardingStorage
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.ui.PayslipViewModel
import com.payslipmax.pdfparser.ui.backup.BackupRestoreViewModel
import com.payslipmax.pdfparser.ui.screens.PayAuditViewModel
import com.payslipmax.pdfparser.ui.screens.guide.GuidePinsModel
import com.payslipmax.pdfparser.ui.screens.guide.GuideViewModel
import com.payslipmax.pdfparser.ui.screens.guide.isGuideEnabled
import com.payslipmax.pdfparser.ui.screens.guide.part2.Part2LookupViewModel
import com.payslipmax.pdfparser.ui.screens.guide.part2.isPart2Enabled
import com.payslipmax.pdfparser.ui.screens.guide.preclaim.PreClaimViewModel
import com.payslipmax.pdfparser.ui.screens.guide.preclaim.isPreClaimEnabled
import com.payslipmax.pdfparser.ui.support.IssueReporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.koin.core.Koin
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Both platforms start Koin from [appKoinModules], so this commonTest runs the real graph on the JVM and on
 * Kotlin/Native (`iosSimulatorArm64Test`). A binding that is missing on one platform would otherwise surface
 * only as a runtime crash on first screen composition. Only the leaves that need a database file or a PDF
 * engine are replaced; every wiring between the modules is the production one.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AppKoinModulesTest {
    // PayslipViewModel launches on Dispatchers.Main, which has no implementation on a plain JVM test.
    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // Every PayslipViewModel starts collectors on viewModelScope, which dispatches on Main. One that is still running when
    // resetMain() removes the test Main resumes on a worker thread and throws "Main dispatcher missing"; kotlinx-coroutines-test
    // then reports it as UncaughtExceptionsBeforeTest on whichever test runs next. So the ones built here are stopped first.
    private val built = mutableListOf<PayslipViewModel>()

    @AfterTest
    fun tearDown() {
        runBlocking { built.forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() } }
        built.clear()
        Dispatchers.resetMain()
    }

    private fun Koin.payslipViewModel(): PayslipViewModel = get<PayslipViewModel>().also(built::add)

    private val testLeaves =
        module {
            // The backup service and its telemetry are `sharedModule` singles, so every test that builds them shares these (see GuideKoinTestDao).
            single<PayslipDao> { GuideKoinTestDao.dao }
            single<FreeSpaceReader> { GuideKoinTestDao.space }
            single<CrashReporter> { GuideKoinTestDao.reporter }
            // The backup service backs up the Part II rows too; this is the one DAO every test that builds it shares (see GuideKoinTestDao).
            single<Part2Dao> { GuideKoinTestDao.dao.part2 }
            single<PdfParser> { FakePdfParser() }
        }

    private fun start(platformModules: List<org.koin.core.module.Module> = emptyList()): Koin =
        koinApplication { modules(appKoinModules(platformModules = listOf(testLeaves) + platformModules)) }.koin

    @Test
    fun everyBindingTheScreensInjectResolves() {
        val koin = start()

        koin.get<PayslipRepository>()
        koin.get<FinancialIntelligenceRepository>()
        koin.get<CrashReporter>()
        koin.get<InstallationIdManager>()
        koin.get<PayslipBackupService>()
        koin.payslipViewModel()
        koin.get<BackupRestoreViewModel>()
        koin.get<PayAuditViewModel>()
        // Resolved by every screen that gates onboarding; unbound it throws on the first composition.
        koin.get<OnboardingManager>()
        // Resolved when Settings opens, for Report an Issue (plan 17 P3).
        koin.get<IssueReporter>()
    }

    @Test
    fun theCardImageShareIsOnePlatformFileShareSoTheLaunchSweepClearsTheFileTheCardScreenWrote() {
        // Plan 25: the launch sweep swallows errors, so an unbound or per-request share would fail silently, not at launch.
        val koin = start()

        assertIs<FileCardImageShare>(koin.get<CardImageShare>())
        assertSame(koin.get<CardImageShare>(), koin.get<CardImageShare>())
    }

    /** Rewritten in P7: the backup view model (not PayslipViewModel) now owns backup and restore, so it is the one wired to the service. */
    @Test
    fun theViewModelBacksUpThroughTheSharedBackupService() {
        val koin = start()

        // Built with a service of its own, a backup would skip the graph's Orders Bank rows, free-space gate and last-backup time.
        assertSame(koin.get<PayslipBackupService>(), koin.get<BackupRestoreViewModel>().service)
    }

    /**
     * WHY (docs/Plan/14a P7): a backup or restore must outlive the sheet closing, Settings leaving the screen and the app lock, and its
     * result must be there when Settings comes back. One instance per process is what keeps it: a per-request one would start each
     * sheet on a fresh Idle and orphan a running restore with its picked file and archive key.
     */
    @Test
    fun theBackupViewModelIsOneInstanceSoWorkOutlivesTheSheetAndTheLock() {
        val koin = start()

        val first = assertNotNull(koin.getOrNull<BackupRestoreViewModel>(), "the app graph binds the backup view model")
        assertSame(first, koin.get<BackupRestoreViewModel>())
    }

    /**
     * WHY (docs/Plan/14a P6): the backup checks free space through the one reader the graph binds, and the view model reports a failure
     * through the graph's telemetry, which reads the officer's choice from the database. Unwired, a full disk fails half-way and the
     * opt-out is ignored, and nothing else in the graph would notice.
     */
    @Test
    fun theBackupChecksTheGraphsFreeSpaceAndReportsThroughTelemetryThatHonoursTheOptOut() =
        runBlocking {
            val koin = start()
            val (dao, space, reporter) = Triple(GuideKoinTestDao.dao, GuideKoinTestDao.space, GuideKoinTestDao.reporter)
            val settings = dao.getSettings()

            // The graph's other screens share this reporter (the Guide records its own load failures), so only backup events count.
            fun backupEvents() = reporter.exceptions.filter { it.first is BackupFailureEvent }
            try {
                space.free = 0L
                val result = koin.get<PayslipBackupService>().backUp(FakeBackupFiles(), Secret.of("Pass#12345"))
                assertIs<BackupStorageFullException>(result.exceptionOrNull())

                val telemetry = koin.get<BackupTelemetry>()
                dao.insertSettings(AppSettingsEntity(isTelemetryEnabled = false))
                telemetry.report(BackupOp.BACKUP, result.exceptionOrNull())
                assertTrue(backupEvents().isEmpty(), "the officer turned telemetry off")
                dao.insertSettings(AppSettingsEntity(isTelemetryEnabled = true))
                telemetry.report(BackupOp.BACKUP, result.exceptionOrNull())
                assertEquals("storage_full", backupEvents().single().second?.get("backup_failure_code"))
                assertSame(telemetry, koin.get<BackupRestoreViewModel>().telemetry)
            } finally {
                space.free = FakeFreeSpaceReader().free
                reporter.exceptions.removeAll { it.first is BackupFailureEvent }
                dao.clearSettings()
                settings?.let { dao.insertSettings(it) }
            }
        }

    @Test
    fun theBackupServiceIsWiredToTheOrdersBankRowsSoABuildCannotDropThem() =
        runBlocking {
            val koin = start()
            val rows = GuideKoinTestDao.dao.part2
            val before = rows.entryCount() + rows.orderCount()
            rows.upsertEntry(Part2EntryEntity("wired-entry", byteArrayOf(1)))

            // Unwired, this stays 0 whatever the device holds: a backup would silently leave the officer's Bank out of the file.
            assertEquals(before + 1, koin.get<PayslipBackupService>().part2ItemCount())
        }

    @Test
    fun onboardingStateIsOneInstanceSoEveryScreenSeesTheSameFlags() {
        val koin = start()

        // App, Dashboard and Pay Audit each ask for the manager; a per-call instance would let one screen
        // dismiss a sheet that another still shows.
        assertSame(koin.get<OnboardingManager>(), koin.get<OnboardingManager>())
    }

    // The Guide graph on its own: the app includes it only where the Guide is enabled (see the next test).
    private fun startGuide(): Koin = koinApplication { modules(sharedModule, guideModule, testLeaves) }.koin

    @Test
    fun guideBindingsExistExactlyWhereTheGuideIsEnabled() {
        // Release keeps the Guide dark until phase E9, and leaving guideModule out lets R8 drop all Guide code from it.
        assertEquals(isGuideEnabled(), start().getOrNull<GuideRepository>() != null)
        assertEquals(isGuideEnabled(), start().getOrNull<GuideViewModel>() != null)
    }

    @Test
    fun preClaimBindingExistsExactlyWhereThePreClaimFlagIsOn() {
        // Dark launch: with the flag off nothing binds the worksheet, so no user can reach it and R8 drops its code from release.
        assertEquals(isPreClaimEnabled(), start().getOrNull<PreClaimViewModel>() != null)
    }

    @Test
    fun learnBindingExistsExactlyWhereThePart2FlagIsOn() {
        // Dark launch: with the flag off nothing binds the Learn model, so no user can reach it and R8 drops its code from release.
        assertEquals(isPart2Enabled(), start().getOrNull<Part2LookupViewModel>() != null)
    }

    @Test
    fun guideRepositoryIsOneInstanceSoTheBundleIsParsedOncePerProcess() {
        val koin = startGuide()

        // Every Guide screen asks for it; a per-call instance would re-read and re-parse 250 KB each time.
        assertSame(koin.get<GuideRepository>(), koin.get<GuideRepository>())
    }

    @Test
    fun guideViewModelIsAppScopedSoTabSwitchesAndLockKeepTheLoadedGuide() {
        val koin = startGuide()

        assertSame(koin.get<GuideViewModel>(), koin.get<GuideViewModel>())
    }

    @Test
    fun theGuideAndTheCardScreensShareOnePinsModelSoAPinShowsEverywhere() {
        val koin = startGuide()

        assertSame(koin.get<GuidePinsModel>(), koin.get<GuideViewModel>().pins)
    }

    @Test
    fun payslipViewModelIsOnePerRequestBecauseEachScreenScopeOwnsItsCollectors() {
        val koin = start()

        // A shared instance would outlive the screen that cancels its scope, and a later screen would get a dead model.
        assertNotSame(koin.payslipViewModel(), koin.payslipViewModel())
    }

    /**
     * WHY (plan 17 P3): off a phone each answer of `provideBillingManager()` is a new stand-in, so "not the same" shows that Koin
     * asks again every time. A `single` would keep a stand-in handed out too early until the app restarts (see SupportModuleAndroidTest).
     */
    @Test
    fun theBillingManagerAndTheIssueReporterAreOnePerRequestSoAnEarlyStandInIsNeverKept() {
        val koin = start()

        assertNotSame(koin.get<BillingManager>(), koin.get<BillingManager>())
        assertNotSame(koin.get<IssueReporter>(), koin.get<IssueReporter>())
    }

    @Test
    fun purchasesTakeTheirBillingManagerFromTheBindingTheSupportReportUses() {
        val billing = FakeBillingManager()
        val koin = start(platformModules = listOf(module { single<BillingManager> { billing } }))

        assertSame(billing, koin.get<BillingSource>().current(), "what Premium asks, each time")
        assertSame<BillingManager>(billing, koin.get<IssueReporter>().billingManager)
    }

    @Test
    fun payAuditViewModelIsOnePerRequestBecauseItOwnsAScopeThatTheScreenDisposes() {
        val koin = start()

        assertNotSame(koin.get<PayAuditViewModel>(), koin.get<PayAuditViewModel>())
    }

    @Test
    fun platformModulesLoadLastSoAPlatformCanReplaceADefault() {
        val storage = FakeOnboardingStorage(hasCompletedOnboarding = true)
        val koin = start(platformModules = listOf(module { single { OnboardingManager(storage) } }))

        assertFalse(koin.get<OnboardingManager>().shouldShowOnboarding())
    }
}
