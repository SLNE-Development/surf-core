package dev.slne.surf.core.core.client.transaction.redis.events.currency

import dev.slne.surf.redis.event.RedisEvent
import kotlinx.serialization.Serializable

@Serializable
class CurrencyEnabledChangedEvent(val currencyName: String, val enabled: Boolean) : RedisEvent()
