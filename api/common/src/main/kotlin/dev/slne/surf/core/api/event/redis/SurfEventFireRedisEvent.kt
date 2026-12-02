package dev.slne.surf.core.api.event.redis

import dev.slne.surf.core.api.event.SurfEvent
import dev.slne.surf.redis.event.RedisEvent
import kotlinx.serialization.Serializable

@Serializable
data class SurfEventFireRedisEvent(
    val event: SurfEvent
) : RedisEvent()