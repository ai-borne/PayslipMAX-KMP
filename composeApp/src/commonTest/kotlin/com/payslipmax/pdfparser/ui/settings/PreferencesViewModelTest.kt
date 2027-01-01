package com.payslipmax.pdfparser.ui.settings

import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.database.AppSettingsEntity
import com.payslipmax.pdfparser.testing.FakeGemmaInstallTelemetry
import com.payslipmax.pdfparser.testing.FakePayslipDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Theme, telemetry choice and profile (docs/Plan/17 P5). Every value is made up. */
@OptIn(ExperimentalCoroutinesApi::class)
class PreferencesViewModelTest {
    private val dao = FakePayslipDao()
    private val telemetry = FakeGemmaInstallTelemetry()
    private val built = mutableListOf<PreferencesViewModel>()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() {
        built.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
    }

    private fun start(stored: AppSettingsEntity? = null): PreferencesViewModel {
        stored?.let { runBlocking { dao.insertSettings(it) } }
        return testPreferences(dao, telemetry).also(built::add)
    }

    private suspend fun row() = assertNotNull(dao.getSettings())

    @Test
    fun aFreshPhoneFollowsTheSystemThemeWithTelemetryOnAndNoProfile() {
        assertEquals(PreferencesUiState("system", isTelemetryEnabled = true, profileName = "", profileCdaNumber = "", profilePanNumber = ""), start().uiState.value)
    }

    /** Building the model is enough: no screen needs to open and nothing needs to be called. */
    @Test
    fun whatWasStoredIsInForceAsSoonAsTheModelIsBuilt() {
        val preferences = start(AppSettingsEntity(appTheme = "dark", isTelemetryEnabled = false, profileName = "Officer", profileCdaNumber = "CDA1", profilePanNumber = PAN))

        assertEquals(PreferencesUiState("dark", isTelemetryEnabled = false, "Officer", "CDA1", PAN), preferences.uiState.value)
        assertFalse(telemetry.isEnabled, "the opt-out must reach what sends the events")
    }

    @Test
    fun theThemeIsSavedAndShown() =
        runTest {
            val preferences = start()

            preferences.setAppTheme("dark")

            assertEquals("dark", preferences.uiState.value.appTheme)
            assertEquals("dark", row().appTheme)
        }

    /** Moved from GemmaInstallTelemetryIntegrationTest with its name. */
    @Test
    fun testTelemetryTogglePersistsAndPropagates() =
        runTest {
            val preferences = start()
            assertTrue(preferences.uiState.value.isTelemetryEnabled)
            assertTrue(telemetry.isEnabled)

            preferences.setTelemetryEnabled(false)
            assertFalse(preferences.uiState.value.isTelemetryEnabled)
            assertFalse(telemetry.isEnabled)
            assertFalse(row().isTelemetryEnabled)

            preferences.setTelemetryEnabled(true)
            assertTrue(preferences.uiState.value.isTelemetryEnabled)
            assertTrue(telemetry.isEnabled)
            assertTrue(row().isTelemetryEnabled)
        }

    /** Moved from PayslipViewModelSettingsTest with its name. */
    @Test
    fun testProfileOverridesSanitizationIntegration() =
        runTest {
            val preferences = start()

            preferences.updateProfileOverrides("  Col K. Singh  ", " cda999 ", " pan1234x ")

            val state = preferences.uiState.value
            assertEquals(Triple("Col K. Singh", "CDA999", "PAN1234X"), Triple(state.profileName, state.profileCdaNumber, state.profilePanNumber))
            val stored = row()
            assertEquals(Triple("Col K. Singh", "CDA999", "PAN1234X"), Triple(stored.profileName, stored.profileCdaNumber, stored.profilePanNumber))
        }

    /** The lock, the PIN and Premium live in the same row and belong to others. */
    @Test
    fun aPreferenceChangeLeavesTheLockAndPremiumAlone() =
        runTest {
            val preferences = start(AppSettingsEntity(isPremiumEnabled = true, isLockEnabled = true, appPinHash = "hash"))

            preferences.setAppTheme("light")
            preferences.setTelemetryEnabled(false)
            preferences.updateProfileOverrides("Officer", "CDA1", PAN)

            assertEquals(
                AppSettingsEntity(
                    isPremiumEnabled = true,
                    appTheme = "light",
                    isLockEnabled = true,
                    appPinHash = "hash",
                    profileName = "Officer",
                    profileCdaNumber = "CDA1",
                    profilePanNumber = PAN,
                    isTelemetryEnabled = false,
                ),
                row(),
            )
        }

    private companion object {
        const val PAN = "ABCPE1234F"
    }
}
