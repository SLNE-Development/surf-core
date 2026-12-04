package dev.slne.surf.core.core.common.util

import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class LifecycleTest {
    @Test
    fun `every shutdown step runs although earlier ones throw or time out`() = runBlocking {
        val ran = mutableListOf<String>()
        val failed = runShutdownSteps {
            step("throws") { ran += "throws"; error("boom") }
            step("times out") { ran += "times out"; withTimeout(10.milliseconds) { awaitCancellation() } }
            step("suspends") { delay(1); ran += "suspends" }
            step("last") { ran += "last" }
        }
        assertEquals(listOf("throws", "times out", "suspends", "last"), ran)
        assertEquals(listOf("throws", "times out"), failed)
    }

    @Test
    fun `shutdown steps run although the caller is cancelled`() = runBlocking {
        val ran = mutableListOf<String>()
        val started = CompletableDeferred<Unit>()
        val job = launch {
            runShutdownSteps {
                step("first") { started.complete(Unit); delay(20); ran += "first" }
                step("second") { delay(1); ran += "second" }
            }
        }
        started.await()
        job.cancel()
        job.join()
        assertEquals(listOf("first", "second"), ran)
    }

    @Test
    fun `runCatchingCancellable turns an inner timeout into a failure`() = runBlocking {
        val result = runCatchingCancellable { withTimeout(10.milliseconds) { awaitCancellation() } }
        assertTrue(result.exceptionOrNull() is TimeoutCancellationException)
    }

    @Test
    fun `runCatchingCancellable turns a foreign cancellation into a failure`() = runBlocking {
        val foreign = CompletableDeferred<Int>().apply { cancel() }
        val result = runCatchingCancellable { foreign.await() }
        assertTrue(result.isFailure)
    }

    @Test
    fun `runCatchingCancellable lets the caller's own cancellation through`() = runBlocking {
        var continued = false
        val deferred = async {
            runCatchingCancellable { awaitCancellation() }
            continued = true
        }
        delay(10)
        deferred.cancel()
        assertThrows<CancellationException> { runBlocking { deferred.await() } }
        assertFalse(continued)
    }

    @Test
    fun `runCatchingCancellable keeps ordinary failures and successes`() = runBlocking {
        assertEquals(3, runCatchingCancellable { 3 }.getOrNull())
        assertTrue(runCatchingCancellable<Int> { error("x") }.exceptionOrNull() is IllegalStateException)
    }
}
