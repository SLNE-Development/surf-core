package dev.slne.surf.core.core.client.transaction.redis.events.currency

import dev.slne.surf.core.core.common.transaction.currency.CurrencyImpl
import dev.slne.surf.redis.event.RedisEvent
import kotlinx.serialization.Serializable

@Serializable
class CurrencyCreatedEvent(
    val currency: CurrencyImpl
) : RedisEvent()