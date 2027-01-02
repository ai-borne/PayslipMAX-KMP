package com.payslipmax.pdfparser.repository

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** WHY (docs/Plan/17 P10): an import or a re-parse that ends after a wipe wrote the payslips back, so the officer's data was never really gone. */
@OptIn(ExperimentalCoroutinesApi::class)
class StoredDataGateTest {
    private val gate = StoredDataGate()

    @Test
    fun aWipeIsRefusedWhileAnyJobRunsAndAllowedAfterTheLastOne() =
        runTest {
            val first = CompletableDeferred<Unit>()
            val second = CompletableDeferred<Unit>()
            val jobs = listOf(first, second).map { launch { gate.job { it.await() } } }
            runCurrent()

            assertNull(gate.alone { "wiped" })
            first.complete(Unit)
            jobs[0].join()
            assertNull(gate.alone { "wiped" }, "one job still writes")

            second.complete(Unit)
            jobs[1].join()
            assertEquals("wiped", gate.alone { "wiped" })
        }

    @Test
    fun aJobStartedDuringAWipeWaitsForItsEnd() =
        runTest {
            val wipe = CompletableDeferred<Unit>()
            var hasWritten = false
            val wiping = async { gate.alone { wipe.await() } }
            runCurrent()
            val job = launch { gate.job { hasWritten = true } }
            runCurrent()
            assertFalse(hasWritten)
            assertNull(gate.alone { "a second wipe" })

            wipe.complete(Unit)
            wiping.await()
            job.join()
            assertTrue(hasWritten)
        }

    /** A job's steps pass the gate too, and they must never wait for a wipe that waits for them. */
    @Test
    fun aJobInsideAJobGoesStraightThrough() =
        runTest {
            assertEquals("inner", gate.job { gate.job { "inner" } })
            assertEquals("wiped", gate.alone { "wiped" }, "both have left")
        }

    @Test
    fun aJobOrAWipeThatFailsOrIsCancelledLeavesTheGateOpen() =
        runTest {
            assertFailsWith<IllegalStateException> { gate.job { error("job") } }
            assertFailsWith<IllegalStateException> { gate.alone { error("wipe") } }
            launch { gate.job { CompletableDeferred<Unit>().await() } }.also { runCurrent() }.cancelAndJoin()

            assertEquals("job", gate.job { "job" })
            assertEquals("wiped", gate.alone { "wiped" })
        }
}
