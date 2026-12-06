package dev.slne.surf.core.core.client.transaction.notification

import com.github.benmanes.caffeine.cache.Caffeine
import dev.slne.surf.redis.event.RedisEvent
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Lets each notification event through once per receiver. A player was told about the same
 * payment twice (message and sound), so a repeated delivery of one event must not notify again.
 *
 * An event is identified by its class, the client that published it, its creation time and the
 * receiver; a repeated delivery carries all four unchanged.
 */
internal class NotificationDeduplicator(ttlSeconds: Long = 30) {
    private val seen = Caffeine.newBuilder()
        .expireAfterWrite(ttlSeconds, TimeUnit.SECONDS)
        .maximumSize(10_000)
        .build<Key, Boolean>()

    /** `true` the first time [event] is seen for [receiver], `false` for every repeat. */
    fun firstDelivery(event: RedisEvent, receiver: UUID): Boolean =
        seen.asMap().putIfAbsent(Key(event::class.java.name, event.originId, event.timestamp, receiver), true) == null

    private data class Key(val type: String, val originId: String?, val timestamp: Long, val receiver: UUID)
}
