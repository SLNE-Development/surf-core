package dev.slne.surf.core.core.client.util

import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class RetryTest {
    @Test
    fun `returns the first successful result`() = runBlocking {
        var calls = 0
        val failures = mutableListOf<Int>()

        val result = retryWithBackoff(
            attempts = 5,
            initialDelay = 1.milliseconds,
            onFailure = { attempt, _ -> failures += attempt },
        ) {
            calls++
            if (calls < 3) error("down") else "loaded"
        }

        assertEquals("loaded", result)
        assertEquals(3, calls)
        assertEquals(listOf(1, 2), failures)
    }

    @Test
    fun `gives up after the last attempt`() = runBlocking {
        var calls = 0

        val result = retryWithBackoff<String>(attempts = 3, initialDelay = 1.milliseconds) {
            calls++
            error("down")
        }

        assertNull(result)
        assertEquals(3, calls)
    }

    @Test
    fun `stops once keepTrying turns false`() = runBlocking {
        var calls = 0
        var online = true

        val result = retryWithBackoff<String>(
            attempts = 5,
            initialDelay = 1.milliseconds,
            keepTrying = { online },
        ) {
            calls++
            online = false
            error("down")
        }

        assertNull(result)
        assertEquals(1, calls)
    }
}
