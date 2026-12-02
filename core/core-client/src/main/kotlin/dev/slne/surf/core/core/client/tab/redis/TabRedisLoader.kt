package dev.slne.surf.core.core.client.tab.redis

import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.tab.hook.FriendsHook

/**
 * Registers tab's listeners on the shared surf-core Redis connection owned by [SurfCoreClient].
 */
object TabRedisLoader {

    /**
     * Registers the tab Redis listeners. Must run before [SurfCoreClient.connectRedis].
     */
    fun register() {
        SurfCoreClient.redisApi.subscribeToEvents(TabRedisEventListener)
        SurfCoreClient.redisApi.subscribeToEvents(FriendsHook)
    }
}
