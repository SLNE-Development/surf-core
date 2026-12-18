package dev.slne.surf.core.core.common.server.redis

import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.redis.event.RedisEvent
import kotlinx.serialization.Serializable
import dev.slne.surf.core.core.common.server.ServerData

/**
 *
 * Requests a change of the maximum player count for a server.
 * Note: This event is only available for backend servers, not for proxy servers.
 *
 * @see CommonSurfServer
 */
@Serializable
data class SurfServerChangeMaxPlayersRedisEvent(
    val server: ServerData,
    val maxPlayers: Int
) : RedisEvent()
