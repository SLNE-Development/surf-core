package dev.slne.surf.core.core.client.transaction.notification

import dev.slne.surf.redis.event.RedisEvent
import java.util.UUID
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NotificationDeduplicatorTest {
    private class TestEvent : RedisEvent()

    @Test
    fun `a repeated delivery of the same event is dropped`() {
        val deduplicator = NotificationDeduplicator()
        val event = TestEvent()
        val receiver = UUID.randomUUID()

        assertTrue(deduplicator.firstDelivery(event, receiver))
        assertFalse(deduplicator.firstDelivery(event, receiver))
    }

    @Test
    fun `another receiver or another event is delivered`() {
        val deduplicator = NotificationDeduplicator()
        val event = TestEvent()

        assertTrue(deduplicator.firstDelivery(event, UUID.randomUUID()))
        assertTrue(deduplicator.firstDelivery(event, UUID.randomUUID()))

        Thread.sleep(2)
        assertTrue(deduplicator.firstDelivery(TestEvent(), UUID.randomUUID()))
    }
}
