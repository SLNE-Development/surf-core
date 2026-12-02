package dev.slne.surf.transaction.core.client.redis.events.currency

import dev.slne.surf.redis.event.RedisEvent
import kotlinx.serialization.Serializable

@Serializable
class CurrencyTransferableChangedEvent(val currencyName: String, val transferable: Boolean) :
    RedisEvent()
