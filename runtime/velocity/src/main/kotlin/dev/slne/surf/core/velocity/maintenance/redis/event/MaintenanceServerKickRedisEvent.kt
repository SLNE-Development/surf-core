package dev.slne.surf.core.velocity.maintenance.redis.event

import dev.slne.surf.redis.event.RedisEvent
import kotlinx.serialization.Serializable

@Serializable
data class MaintenanceServerKickRedisEvent(val serverName: String) : RedisEvent()
