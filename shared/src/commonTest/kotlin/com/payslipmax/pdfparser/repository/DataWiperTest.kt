package com.payslipmax.pdfparser.repository

import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.database.toEncryptedEntity
import com.payslipmax.pdfparser.telemetry.CrashReporter
import com.payslipmax.pdfparser.testing.FakeCrashReporter
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.FakePdfParser
import com.payslipmax.pdfparser.testing.SyntheticMonths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** WHY (docs/Plan/17 P10, bug B7): "Reset App & Clear Data" must do what its question says, all of it, in an order that never loses the PIN before the data. */
class DataWiperTest {
    private val reporter = FakeCrashReporter()
    private val dao = FakePayslipDao()
    private val leaky = IllegalStateException("/data/made/up/payslips.db ABCDE1234F 98765.43")
    private val gate = StoredDataGate()
    private val steps = mutableListOf<String>()
    private var areCopiesGone = true
    private var tidying: suspend () -> Unit = {}

    private val copies =
        object : PrivateCopy {
            override fun sweep(): Boolean {
                steps += "copies"
                return areCopiesGone
            }
        }
    private val wiper =
        DataWiper(PayslipRepository(dao, FakePdfParser(), Dispatchers.Unconfined), AppSettingsStore(dao), PrivateCopies(listOf(copies)), gate, { tidying() }, Dispatchers.Unconfined)

    private val settings =
        AppSettingsEntity(
            isPremiumEnabled = true,
            appTheme = "dark",
            isLockEnabled = true,
            appPinHash = "made-up-hash",
            profileName = "Test Officer",
            profileCdaNumber = "00/000/000000X",
            profilePanNumber = "MADE-UP-PAN",
            useLocalAi = true,
            isTelemetryEnabled = false,
        )

    @BeforeTest
    fun setUp() {
        stopKoin()
        startKoin { modules(module { single<CrashReporter> { reporter } }) }
    }

    @AfterTest
    fun tearDown() = stopKoin()

    private suspend fun fillThePhone() {
        dao.insertSettings(settings)
        dao.insertPayslip(SyntheticMonths.payslip(2024, 8, dsopBalance = 1_100_000.0).toEncryptedEntity())
    }

    private suspend fun months() = dao.getAllPayslips().first().map { it.dateStr }

    private suspend fun isPinSet() = dao.getSettings()?.let { it.isLockEnabled || it.appPinHash.isNotEmpty() }

    @Test
    fun aWipeRemovesThePayslipsThePinAndTheCopiesAndKeepsEveryOtherSetting() =
        runTest {
            fillThePhone()

            assertEquals(WipeResult.DONE, wiper.wipe())

            assertEquals(emptyList(), months())
            assertEquals(settings.copy(isLockEnabled = false, appPinHash = ""), dao.getSettings())
            assertEquals(listOf("copies"), steps)
        }

    /** WHY: with the PIN gone first, a wipe that then fails would leave the payslips on a phone anyone can open. */
    @Test
    fun whenThePayslipsCannotBeDeletedNothingElseIsTouched() =
        runTest {
            fillThePhone()
            dao.failClearAllWith = leaky

            assertEquals(WipeResult.NOTHING_DELETED, wiper.wipe())

            assertEquals(listOf("08/2024"), months())
            assertEquals(settings, dao.getSettings())
            assertEquals(emptyList(), steps)
            assertEquals(0, wiper.wipes.value, "nobody may drop what is still stored")
        }

    @Test
    fun whenThePinStaysOnTheAnswerSaysSoAndTheCopiesStillGo() =
        runTest {
            fillThePhone()
            dao.failInsertSettingsWhen = { true }

            assertEquals(WipeResult.PIN_KEPT, wiper.wipe())

            assertEquals(emptyList(), months())
            assertEquals(true, isPinSet())
            assertEquals(listOf("copies"), steps)
        }

    @Test
    fun aCopyThatCannotBeDeletedIsReported() =
        runTest {
            fillThePhone()
            areCopiesGone = false

            assertEquals(WipeResult.COPY_KEPT, wiper.wipe())

            assertEquals(false, isPinSet())
        }

    /** Owner answer Q10: the payslips are deleted whether or not the database could be tidied. */
    @Test
    fun aDatabaseThatCannotBeTidiedDoesNotFailTheWipe() =
        runTest {
            fillThePhone()
            tidying = { throw leaky }

            assertEquals(WipeResult.DONE, wiper.wipe())
        }

    @Test
    fun theOthersHearOfAWipeOnceThePayslipsAreGone() =
        runTest {
            fillThePhone()

            wiper.wipe()
            assertEquals(1, wiper.wipes.value)
            wiper.wipe()
            assertEquals(2, wiper.wipes.value)
        }

    @Test
    fun whileAJobWritesPayslipsNothingIsDeleted() =
        runTest {
            fillThePhone()

            val answer = gate.job { wiper.wipe() }

            assertEquals(WipeResult.BUSY, answer)
            assertEquals(listOf("08/2024"), months())
            assertEquals(settings, dao.getSettings())
        }

    @Test
    fun aFailureIsLoggedByItsTypeOnly() =
        runTest {
            dao.failClearAllWith = leaky
            wiper.wipe()
            dao.failClearAllWith = null
            tidying = { throw leaky }
            wiper.wipe()

            assertEquals(
                listOf(
                    "ERROR [DataWiper] Deleting the payslip data failed: IllegalStateException",
                    "ERROR [DataWiper] Tidying the database failed: IllegalStateException",
                ),
                reporter.logs,
            )
            assertTrue(reporter.exceptions.isEmpty())
        }
}
