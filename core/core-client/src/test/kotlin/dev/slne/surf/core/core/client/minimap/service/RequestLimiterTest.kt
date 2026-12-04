package dev.slne.surf.core.core.client.minimap.service

import java.util.*
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RequestLimiterTest {

    private var now = 0L
    private val limiter = RequestLimiter(burst = 3, window = 1.seconds, nanoTime = { now })
    private val player = UUID.randomUUID()

    private fun answered(times: Int, channel: String = "journeymap:perm_req") =
        (1..times).count { limiter.tryAcquire(player, channel) }

    @Test
    fun `a flood only gets the burst answered`() {
        assertEquals(3, answered(100))
    }

    @Test
    fun `the next window answers again`() {
        answered(100)
        now += 1.seconds.inWholeNanoseconds

        assertEquals(3, answered(100))
    }

    @Test
    fun `a request later in the same window is still limited`() {
        answered(3)
        now += 999.milliseconds.inWholeNanoseconds

        assertFalse(limiter.tryAcquire(player, "journeymap:perm_req"))
    }

    @Test
    fun `channels and players are counted apart`() {
        answered(3)

        assertTrue(limiter.tryAcquire(player, "worldinfo:world_id"))
        assertTrue(limiter.tryAcquire(UUID.randomUUID(), "journeymap:perm_req"))
    }

    @Test
    fun `a player who left starts afresh`() {
        answered(3)
        limiter.forget(player)

        assertEquals(3, answered(3))
    }
}
