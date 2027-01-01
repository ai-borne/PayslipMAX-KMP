package com.payslipmax.pdfparser.repository

import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.testing.FakePayslipDao
import com.payslipmax.pdfparser.testing.SlowSettingsDao
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The settings row's one owner (docs/Plan/17 P5). Two things matter most: changes made at the same moment all survive (bug B6), and nothing
 * is handed out before the database has answered, because the defaults say "no lock". Every value is made up.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AppSettingsStoreTest {
    private val stored = FakePayslipDao()
    private val slowDao = SlowSettingsDao(stored)
    private val store = AppSettingsStore(slowDao)

    @Test
    fun aThemeAndATelemetryChoiceMadeTogetherBothSurvive() =
        runTest {
            launch { store.update { it.copy(appTheme = "dark") } }
            launch { store.update { it.copy(isTelemetryEnabled = false) } }
            advanceUntilIdle()

            assertEquals(AppSettingsEntity(appTheme = "dark", isTelemetryEnabled = false), stored.getSettings())
        }

    @Test
    fun premiumAndAPinResetMadeTogetherBothSurvive() =
        runTest {
            stored.insertSettings(AppSettingsEntity(isLockEnabled = true, appPinHash = "hash"))
            launch { store.update { it.copy(isPremiumEnabled = true) } }
            launch { store.update { it.copy(isLockEnabled = false, appPinHash = "") } }
            advanceUntilIdle()

            assertEquals(AppSettingsEntity(isPremiumEnabled = true), stored.getSettings())
        }

    /** The officer's last tap must win, so changes run in the order they were made. */
    @Test
    fun changesToTheSameSettingRunInOrder() =
        runTest {
            listOf("dark", "light", "system", "dark").forEach { theme -> launch { store.update { it.copy(appTheme = theme) } } }
            advanceUntilIdle()

            assertEquals("dark", stored.getSettings()?.appTheme)
        }

    /** SECURITY: a default ("no lock") handed out here would open a locked app, and it would stay open. */
    @Test
    fun nothingIsHandedOutBeforeTheDatabaseAnswers() =
        runTest {
            val locked = AppSettingsEntity(isLockEnabled = true, appPinHash = "hash")
            stored.insertSettings(locked)
            val received = mutableListOf<AppSettingsEntity>()
            val reader = launch { store.settings.collect { received += it } }

            runCurrent()
            assertTrue(received.isEmpty(), "\"not read yet\" must not look like a value")
            advanceUntilIdle()

            assertEquals(listOf(locked), received)
            reader.cancel()
        }

    @Test
    fun aPhoneThatNeverSavedASettingGetsTheDefaultsOnceTheDatabaseSaysSo() =
        runTest {
            assertEquals(AppSettingsEntity(), store.settings.first())
            assertEquals(AppSettingsEntity(), store.current())
            assertNull(stored.getSettings(), "reading must not create the row")
        }

    @Test
    fun aChangeThatChangesNothingIsNotWritten() =
        runTest {
            store.update { it.copy(isPremiumEnabled = false) }
            assertEquals(0, slowDao.settingsWrites)

            store.update { it.copy(isPremiumEnabled = true) }
            store.update { it.copy(isPremiumEnabled = true) }
            assertEquals(1, slowDao.settingsWrites)
        }

    @Test
    fun aFailedOrCancelledChangeDoesNotBlockTheNextOne() =
        runTest {
            stored.failInsertSettingsWhen = { it.appTheme == "broken" }
            assertFailsWith<RuntimeException> { store.update { it.copy(appTheme = "broken") } }
            val abandoned = launch { store.update { it.copy(appTheme = "abandoned") } }
            runCurrent()
            abandoned.cancel()

            store.update { it.copy(appTheme = "dark") }

            assertEquals("dark", stored.getSettings()?.appTheme)
        }

    /** Moved from PayslipRepositoryTest with its name: every setting the officer saves must come back as saved. */
    @Test
    fun testSettingsPersistence() =
        runTest {
            store.update {
                it.copy(
                    isPremiumEnabled = true,
                    appTheme = "dark",
                    isLockEnabled = true,
                    appPinHash = "hashedpin123",
                    profileName = "Col Officer Officer",
                    profileCdaNumber = "12345A",
                    profilePanNumber = "ABCDE1234F",
                    useLocalAi = true,
                    isTelemetryEnabled = false,
                )
            }

            val saved = store.current()
            assertTrue(saved.isPremiumEnabled)
            assertEquals("dark", saved.appTheme)
            assertTrue(saved.isLockEnabled)
            assertEquals("hashedpin123", saved.appPinHash)
            assertEquals("Col Officer Officer", saved.profileName)
            assertEquals("12345A", saved.profileCdaNumber)
            assertEquals("ABCDE1234F", saved.profilePanNumber)
            assertTrue(saved.useLocalAi)
            assertFalse(saved.isTelemetryEnabled)
        }
}
