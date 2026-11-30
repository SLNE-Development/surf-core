package dev.slne.surf.core.core.common.player.redis

import dev.slne.surf.api.core.serializer.adventure.component.SerializableComponent
import dev.slne.surf.redis.event.RedisEvent
import java.util.*
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable

@Serializable
data class SurfPlayerMessageRedisEvent(
    val uuid: @Contextual UUID,
    val message: SerializableComponent
) : RedisEvent()
