package com.payslipmax.pdfparser.di

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.database.PayslipDao
import com.payslipmax.pdfparser.database.RepresentationDraftEntity
import com.payslipmax.pdfparser.repository.FinancialIntelligenceRepository
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.ui.datatools.dataToolsTestModule
import com.payslipmax.pdfparser.ui.representation.RepresentationViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame

/** Koin's side of the letters' view model (docs/Plan/17 P4). Kept apart from [AppKoinModulesTest] like [Part2WiringTest]. */
@OptIn(ExperimentalCoroutinesApi::class)
class RepresentationWiringTest {
    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    /**
     * WHY: one instance per process, as for backup. A new one per visit would start with an empty list, so an officer who has letters would
     * see "no discrepancies" each time, and a save would belong to a model whose screen is closing. Saves go to the repository Koin binds.
     */
    @Test
    fun theLettersModelIsOneInstanceOverTheBoundRepositorySoASaveAndTheListOutliveTheScreen() =
        runBlocking {
            val dao = FakePayslipDao()
            val repository = FinancialIntelligenceRepository(dao, Dispatchers.Unconfined)
            val koin = koinApplication { modules(representationModule(), module { single { repository } }, dataToolsTestModule()) }.koin
            val model = koin.get<RepresentationViewModel>()
            assertSame(model, koin.get<RepresentationViewModel>())

            val letter = RepresentationDraftEntity("letter", "01/2031", "TPTA_ENTITLEMENT", "PCDA_O_PUNE", "A made-up subject", "Text", 1L)
            model.updateDraft(letter)

            assertEquals(listOf(letter), dao.getAllRepresentationDrafts().first())
            model.viewModelScope.cancel()
        }

    /** WHY: the screen asks Koin for the model when it opens, so a missing binding would crash both apps there, and nowhere earlier. */
    @Test
    fun theAppGraphBindsTheLettersModel() {
        // The shared test DAO, because `sharedModule` keeps the repository it builds for every later test (see GuideKoinTestDao).
        val koin = koinApplication { modules(appKoinModules(listOf(module { single<PayslipDao> { GuideKoinTestDao.dao } }))) }.koin

        assertNotNull(koin.getOrNull<RepresentationViewModel>())
    }
}
