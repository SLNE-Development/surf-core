package dev.slne.surf.monitoring.error

import java.util.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ErrorThrottleTest {
    private var now = 0L
    private val throttle = ErrorThrottle(maxPerFingerprint = 3, maxPerPlayer = 2, clock = { now })
    private val fingerprint = listOf("com.example.Broken", "run")
    private val alice = UUID.randomUUID()
    private val bob = UUID.randomUUID()

    @Test
    fun `storms are cut per fingerprint`() {
        val sent = (1..5).map { throttle.admit(Capture.LISTENER, fingerprint, null, "C$it") }
        assertEquals(listOf(true, true, true, false, false), sent.map { it.send })
        assertEquals((1..5).map { "C$it" }, sent.map { it.code })
    }

    @Test
    fun `command failures are cut per player and repeats get the sent code`() {
        val first = throttle.admit(Capture.COMMAND, fingerprint, alice, "A1")
        val second = throttle.admit(Capture.COMMAND, fingerprint, alice, "A2")
        val third = throttle.admit(Capture.COMMAND, fingerprint, alice, "A3")

        assertTrue(first.send && second.send)
        assertFalse(third.send)
        assertEquals("A1", third.code)

        // another player has a window of their own
        assertTrue(throttle.admit(Capture.COMMAND, fingerprint, bob, "B1").send)
    }

    @Test
    fun `a new minute opens a new window`() {
        repeat(2) { throttle.admit(Capture.CONNECTION, fingerprint, alice, "A$it") }
        assertFalse(throttle.admit(Capture.CONNECTION, fingerprint, alice, "late").send)

        now += 60_000
        val next = throttle.admit(Capture.CONNECTION, fingerprint, alice, "N1")
        assertTrue(next.send)
        assertEquals("N1", next.code)
    }
}
