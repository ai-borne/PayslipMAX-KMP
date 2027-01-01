package com.payslipmax.pdfparser.di

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.guide.domain.GuideProfileProvider
import com.payslipmax.pdfparser.parser.PdfParser
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.AuditHistoryUpdater
import com.payslipmax.pdfparser.repository.FinancialIntelligenceRepository
import com.payslipmax.pdfparser.repository.PayslipRepository
import com.payslipmax.pdfparser.repository.PayslipStore
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.SyntheticMonths
import com.payslipmax.pdfparser.testing.WatchedPayslipsDao
import com.payslipmax.pdfparser.ui.PayslipViewModel
import com.payslipmax.pdfparser.ui.screens.guide.isGuideEnabled
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.time.Duration.Companion.seconds

/** Koin's side of the payslip list and the chosen month (docs/Plan/17 P7), on the real app graph and, in `iosSimulatorArm64Test`, the iPhone's. */
@OptIn(ExperimentalCoroutinesApi::class)
class PayslipStoreWiringTest {
    private val stored = FakePayslipDao()
    private val dao = WatchedPayslipsDao(stored)

    // Its own repositories and a module function of its own, because `sharedModule` and `appModule` keep the singles they built for an earlier test.
    private val leaves =
        module {
            single<PayslipDao> { dao }
            single<PdfParser> { FakePdfParser() }
            single { PayslipRepository(get(), get(), Dispatchers.Unconfined) }
            single { FinancialIntelligenceRepository(get(), Dispatchers.Unconfined) }
            single { AppSettingsStore(get()) }
        }
    private val koin = koinApplication { modules(appKoinModules(listOf(leaves, payslipStoreModule()))) }.koin
    private val built = mutableListOf<PayslipViewModel>()

    /** `guideModule` keeps its singles too. Closing a Koin that loaded it drops them, so neither this test nor a later one gets the other's payslips. */
    private fun forgetTheGuidesSingles() = koinApplication { modules(guideModule) }.close()

    @BeforeTest
    fun setUp() {
        forgetTheGuidesSingles()
        Dispatchers.setMain(UnconfinedTestDispatcher())
        runBlocking {
            listOf(2023 to 5, 2024 to 8).forEach { (year, month) -> stored.insertPayslip(SyntheticMonths.payslip(year, month, dsopBalance = 1_100_000.0).toEncryptedEntity()) }
        }
    }

    // Cancelled and waited for, as in AppKoinModulesTest: a collector still stopping when the test Main goes away fails whichever test is next.
    @AfterTest
    fun tearDown() {
        val scopes = built.map { it.viewModelScope } + koin.get<CoroutineScope>(payslipStoreScope)
        runBlocking { scopes.forEach { it.coroutineContext.job.cancelAndJoin() } }
        forgetTheGuidesSingles()
        Dispatchers.resetMain()
    }

    private fun viewModel() = koin.get<PayslipViewModel>().also(built::add)

    private fun loadedStore() = koin.get<PayslipStore>().also { store -> runBlocking { withTimeout(5.seconds) { store.loadedPayslips.first() } } }

    /** WHY: a recreated Android activity gets a new view model. With a store of its own it would show another month and decrypt every payslip again. */
    @Test
    fun everyViewModelReadsTheOneStore() {
        val store = loadedStore()
        val (first, second) = viewModel() to viewModel()

        first.selectByYearMonth(2023, 5)

        assertSame(store.state, first.storedPayslips)
        assertSame(store.state, second.storedPayslips)
        assertEquals("05/2023", second.storedPayslips.value.selectedMonth)
        assertSame(koin.get<AuditHistoryUpdater>(), first.auditHistory)
        assertSame(first.auditHistory, second.auditHistory)
    }

    /** WHY (bug B3): each lasting reader decrypts every payslip on every change. The Guide's figure cards used to be a second one. */
    @Test
    fun twoViewModelsAndTheGuideAreOneReader() {
        loadedStore()
        viewModel()
        viewModel()

        assertEquals(1, dao.readers)
        if (!isGuideEnabled()) return

        runBlocking {
            val guideHasThePayslips = CompletableDeferred<Unit>()
            val openFigureCard = launch { koin.get<GuideProfileProvider>().profile().collect { guideHasThePayslips.complete(Unit) } }
            withTimeout(5.seconds) { guideHasThePayslips.await() }
            assertEquals(1, dao.readers, "the Guide is still reading, from the store")
            openFigureCard.cancelAndJoin()
        }
    }

    /** WHY: the repair of an incomplete audit history is started by building the updater, and the view model is what asks for it at launch. */
    @Test
    fun openingTheAppRepairsAnIncompleteAuditHistory() {
        viewModel()

        val months = runBlocking { withTimeout(5.seconds) { stored.getAllLedgerRecords().first { it.size == 2 }.map { it.dateStr } } }

        assertEquals(setOf("05/2023", "08/2024"), months.toSet())
    }
}
