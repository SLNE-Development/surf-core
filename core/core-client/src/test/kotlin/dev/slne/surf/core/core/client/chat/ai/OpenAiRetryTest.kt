package dev.slne.surf.core.core.client.chat.ai

import java.io.IOException
import java.net.http.HttpTimeoutException
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class OpenAiRetryTest {
    private data class Reply(val status: Int, val retryAfterMs: String? = null, val retryAfter: String? = null)

    private val slept = mutableListOf<Duration>()

    private fun sendAll(vararg outcomes: Any): Pair<Reply, Int> = runBlocking {
        var calls = 0
        val reply = OpenAiRetry.send(
            status = Reply::status,
            retryAfterMs = Reply::retryAfterMs,
            retryAfter = Reply::retryAfter,
            sleep = { slept += it },
        ) {
            when (val outcome = outcomes[calls++]) {
                is Reply -> outcome
                is IOException -> throw outcome
                else -> error("unexpected outcome $outcome")
            }
        }
        reply to calls
    }

    @Test
    fun `transient statuses are retryable and client errors are not`() {
        listOf(408, 409, 429, 500, 502, 503, 504).forEach { assertTrue(OpenAiRetry.isRetryable(it), "$it") }
        listOf(200, 400, 401, 403, 404, 422).forEach { assertFalse(OpenAiRetry.isRetryable(it), "$it") }
    }

    @Test
    fun `a 429 is retried until the request succeeds`() {
        val (reply, calls) = sendAll(Reply(429), Reply(503), Reply(200))

        assertEquals(200, reply.status)
        assertEquals(3, calls)
        assertEquals(2, slept.size)
    }

    @Test
    fun `a connection failure or timeout is retried`() {
        val (reply, calls) = sendAll(IOException("connection reset"), HttpTimeoutException("timed out"), Reply(200))

        assertEquals(200, reply.status)
        assertEquals(3, calls)
    }

    @Test
    fun `the last transient reply is returned once the retries are used up`() {
        val (reply, calls) = sendAll(Reply(503), Reply(503), Reply(429), Reply(200))

        assertEquals(429, reply.status)
        assertEquals(1 + OpenAiRetry.MAX_RETRIES, calls)
    }

    @Test
    fun `the last connection failure is rethrown once the retries are used up`() {
        assertThrows<IOException> { sendAll(IOException("1"), IOException("2"), IOException("3"), Reply(200)) }
    }

    @Test
    fun `a client error is not retried`() {
        val (reply, calls) = sendAll(Reply(401), Reply(200))

        assertEquals(401, reply.status)
        assertEquals(1, calls)
        assertTrue(slept.isEmpty())
    }

    @Test
    fun `the server's retry delay is honoured`() {
        sendAll(Reply(429, retryAfterMs = "1500"), Reply(429, retryAfter = "3"), Reply(200))

        assertEquals(listOf(1500.milliseconds, 3.seconds), slept)
    }

    @Test
    fun `the backoff doubles, is capped and carries at most 25 percent jitter`() {
        val none = object : Random() {
            override fun nextBits(bitCount: Int) = 0
        }
        assertEquals(500.milliseconds, OpenAiRetry.delayBefore(0, random = none))
        assertEquals(1.seconds, OpenAiRetry.delayBefore(1, random = none))
        assertEquals(8.seconds, OpenAiRetry.delayBefore(10, random = none))

        repeat(100) {
            val wait = OpenAiRetry.delayBefore(1)
            assertTrue(wait in 750.milliseconds..1.seconds, "$wait")
        }
    }

    @Test
    fun `an absurd or negative server delay falls back to the backoff`() {
        val wait = OpenAiRetry.delayBefore(0, retryAfter = "3600")
        assertTrue(wait <= 500.milliseconds, "$wait")
        assertTrue(OpenAiRetry.delayBefore(0, retryAfterMs = "-5") <= 500.milliseconds)
    }
}
