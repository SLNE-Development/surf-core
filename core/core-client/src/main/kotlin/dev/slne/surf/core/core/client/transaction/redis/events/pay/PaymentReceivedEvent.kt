package dev.slne.surf.core.core.client.transaction.redis.events.pay

import dev.slne.surf.api.core.serializer.java.uuid.SerializableUUID
import dev.slne.surf.core.core.client.transaction.redis.serializer.NetworkCurrency
import dev.slne.surf.redis.event.RedisEvent
import kotlinx.serialization.Serializable

/**
 * Published when a player received money from another player, so the server of the receiver
 * notifies them.
 *
 * Redis identifies events by their fully qualified class name; since every server switches to
 * surf-core 3.0 at once, the former `dev.slne.surf.transaction.paper.redis.events.pay` package was
 * dropped.
 */
@Serializable
class PaymentReceivedEvent(
    val receiverUUID: SerializableUUID,
    val senderName: String,
    val currency: NetworkCurrency,
    val amount: Double
) : RedisEvent()
