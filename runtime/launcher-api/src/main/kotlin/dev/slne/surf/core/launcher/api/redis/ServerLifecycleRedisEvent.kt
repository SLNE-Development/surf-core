package dev.slne.surf.core.launcher.api.redis

import dev.slne.surf.redis.event.RedisEvent
import kotlinx.serialization.Serializable

/**
 * Wire form of the server lifecycle events (`SurfServerStartEvent`, `SurfServerOnlineEvent`,
 * `SurfServerStoppingEvent` in `dev.slne.surf.core.api.server.event`). Published by the server
 * itself, or by the surf-core launcher for the servers it starts; every surf-core plugin turns it
 * into the matching surf-api event. Internal transport, not part of the plugin API.
 *
 * Lives in launcher-api because the launcher publishes it and depends only on this module and
 * surf-core-api-common.
 */
@Serializable
data class ServerLifecycleRedisEvent(
    val serverName: String,
    val phase: Phase,
) : RedisEvent() {
    enum class Phase {
        STARTING,
        ONLINE,
        STOPPING,
    }
}
