package dev.slne.surf.core.velocity.connection.command

import java.util.*
import kotlin.time.Duration.Companion.minutes
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LinkAttemptsTest {
    private var now = 0L
    private val attempts = LinkAttempts(maxAttempts = 3, window = 1.minutes) { now }

    @Test
    fun `refuses attempts beyond the limit of the window`() {
        val uuid = UUID.randomUUID()
        repeat(3) { assertTrue(attempts.tryAcquire(uuid)) }
        assertFalse(attempts.tryAcquire(uuid))
        assertTrue(attempts.tryAcquire(UUID.randomUUID()), "other players are not affected")
    }

    @Test
    fun `attempts older than the window no longer count`() {
        val uuid = UUID.randomUUID()
        repeat(3) { attempts.tryAcquire(uuid) }
        now += 60_000

        assertTrue(attempts.tryAcquire(uuid))
    }
}
