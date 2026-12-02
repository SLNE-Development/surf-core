package dev.slne.surf.core.core.client.transaction.redis.events.transaction

import dev.slne.surf.api.core.serializer.java.uuid.SerializableUUID
import dev.slne.surf.core.core.client.transaction.redis.serializer.NetworkCurrency
import dev.slne.surf.redis.event.RedisEvent
import kotlinx.serialization.Serializable

/**
 * Published when an administrator added money to or removed money from a player's balance, so the
 * server of that player notifies them.
 *
 * Redis identifies events by their fully qualified class name; since every server switches to
 * surf-core 3.0 at once, the former `dev.slne.surf.transaction.paper.redis.events.transaction`
 * package was dropped.
 */
@Serializable
class AdminTransactionEvent(
    val receiverUuid: SerializableUUID,
    val currency: NetworkCurrency,
    val amount: Double,
    val senderName: String,
    val added: Boolean
) : RedisEvent()
