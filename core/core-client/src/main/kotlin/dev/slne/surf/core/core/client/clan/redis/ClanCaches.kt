package dev.slne.surf.core.core.client.clan.redis

import dev.slne.surf.core.core.client.clan.services.ClientClanService
import dev.slne.surf.core.core.common.coreRedisKey

/**
 * The clan caches kept on the shared surf-core Redis connection.
 */
object ClanCaches {
    /** The Redis key of the clan cache called [name]. */
    fun key(name: String) = coreRedisKey("clan", name)

    suspend fun invalidateAll() {
        ClientClanService.invalidateCaches()
    }
}
