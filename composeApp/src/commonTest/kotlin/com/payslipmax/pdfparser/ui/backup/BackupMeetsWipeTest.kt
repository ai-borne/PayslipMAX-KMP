package com.payslipmax.pdfparser.ui.backup

import com.payslipmax.pdfparser.crypto.Secret
import com.payslipmax.pdfparser.repository.AppSettingsStore
import com.payslipmax.pdfparser.repository.DataWiper
import com.payslipmax.pdfparser.repository.PrivateCopies
import com.payslipmax.pdfparser.repository.RestoreMode
import com.payslipmax.pdfparser.repository.WipeResult
import com.payslipmax.pdfparser.ui.screens.BackupContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** WHY (docs/Plan/17 P10): a wipe in the middle of a backup gives a backup with half the data; in the middle of a restore, the restored rows come back. */
@OptIn(ExperimentalCoroutinesApi::class)
class BackupMeetsWipeTest {
    private val worker = StandardTestDispatcher()
    private val phone = BackupViewModelHarness(serviceDispatcher = worker)
    private val wiper = DataWiper(phone.repository, AppSettingsStore(phone.dao), PrivateCopies(emptyList()), phone.gate, {}, Dispatchers.Unconfined)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher(worker.scheduler))

    @AfterTest
    fun tearDown() {
        phone.clear()
        Dispatchers.resetMain()
    }

    private fun test(body: suspend TestScope.() -> Unit) =
        runTest(worker) {
            phone.seedPayslip("08/2024")
            body()
        }

    @Test
    fun aWipeIsRefusedWhileABackupIsWritten() =
        test {
            phone.viewModel.backUp(Secret.of(BackupViewModelHarness.PASSWORD), BackupContents(1, 0))

            assertEquals(WipeResult.BUSY, wiper.wipe())
            advanceUntilIdle()

            assertIs<BackupUiState.Done>(phone.viewModel.state.value)
            assertEquals(WipeResult.DONE, wiper.wipe())
        }

    /** The preview writes nothing and may stay on screen for as long as the officer likes, so it must not block a wipe; the restore itself does. */
    @Test
    fun aWipeIsRefusedWhileARestoreWritesButNotWhileItOnlyShowsThePreview() =
        test {
            val picked = phone.pickedBackupOfTheDevice()
            phone.viewModel.restore(picked, Secret.of(BackupViewModelHarness.PASSWORD))
            advanceUntilIdle()
            assertIs<BackupUiState.Preview>(phone.viewModel.state.value)
            assertEquals(WipeResult.DONE, wiper.wipe())

            phone.viewModel.commit(RestoreMode.REPLACE)
            assertEquals(WipeResult.BUSY, wiper.wipe())
            advanceUntilIdle()

            assertEquals(listOf("08/2024"), phone.payslipDates())
        }
}
