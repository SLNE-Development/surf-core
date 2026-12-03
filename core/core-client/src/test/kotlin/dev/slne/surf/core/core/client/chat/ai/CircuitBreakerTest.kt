package dev.slne.surf.core.core.client.chat.ai

import kotlin.time.Duration.Companion.minutes
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CircuitBreakerTest {
    private var time = 0L
    private val breaker = CircuitBreaker(failureThreshold = 3, openFor = 1.minutes, now = { time })

    @Test
    fun `it opens after the threshold of failures in a row and closes again after the open time`() {
        repeat(2) { breaker.recordFailure() }
        assertTrue(breaker.allowsRequest())

        breaker.recordFailure()
        assertFalse(breaker.allowsRequest())

        time += 1.minutes.inWholeMilliseconds
        assertTrue(breaker.allowsRequest())
    }

    @Test
    fun `a success resets the failures`() {
        repeat(2) { breaker.recordFailure() }
        breaker.recordSuccess()
        repeat(2) { breaker.recordFailure() }

        assertTrue(breaker.allowsRequest())
    }
}

class AiModerationMessageTypesTest {
    @Test
    fun `private messages are not moderated by default`() {
        val config = dev.slne.surf.core.core.client.chat.config.AiModerationConfig()

        assertTrue(config.moderates(dev.slne.surf.core.api.chat.message.MessageType.GLOBAL))
        assertTrue(config.moderates(dev.slne.surf.core.api.chat.message.MessageType("CLAN_CHAT")))
        assertFalse(config.moderates(dev.slne.surf.core.api.chat.message.MessageType.DIRECT))
    }

    @Test
    fun `listed types are moderated regardless of case`() {
        val config = dev.slne.surf.core.core.client.chat.config.AiModerationConfig(messageTypes = listOf("direct"))

        assertTrue(config.moderates(dev.slne.surf.core.api.chat.message.MessageType.DIRECT))
    }
}
