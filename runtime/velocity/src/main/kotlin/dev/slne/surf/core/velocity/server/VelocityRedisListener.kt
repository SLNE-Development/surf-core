package dev.slne.surf.core.velocity.server

import com.github.benmanes.caffeine.cache.Caffeine
import com.sksamuel.aedile.core.expireAfterWrite
import dev.slne.surf.api.core.util.random
import dev.slne.surf.core.api.server.state.SurfServiceStatus
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.core.common.player.redis.SurfPlayerMessageRedisEvent
import dev.slne.surf.core.core.common.player.redis.SurfPlayerResyncRedisEvent
import dev.slne.surf.core.launcher.api.redis.ServiceStatusRedisEvent
import dev.slne.surf.core.velocity.player.surfPlayerSyncTask
import dev.slne.surf.core.velocity.plugin
import dev.slne.surf.redis.event.OnRedisEvent
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import kotlin.jvm.optionals.getOrNull
import kotlin.time.Duration.Companion.seconds

object VelocityRedisListener {
    @OnRedisEvent
    fun onSurfPlayerMessage(event: SurfPlayerMessageRedisEvent) {
        plugin.proxy.getPlayer(event.uuid).getOrNull()?.sendMessage(event.message)
    }

    @OnRedisEvent
    fun onSurfPlayerResync(event: SurfPlayerResyncRedisEvent) {
        surfPlayerSyncTask.syncPlayers()
    }

    private val instableConnectionCache = Caffeine.newBuilder()
        .expireAfterWrite(10.seconds)
        .build<Int, ServiceStatusRedisEvent>()

    val ignoringPlayers: ConcurrentHashMap.KeySetView<UUID, Boolean> = ConcurrentHashMap.newKeySet()

    @OnRedisEvent
    fun onServiceStatus(event: ServiceStatusRedisEvent) {
        val status = event.status
        val cachedAmount = instableConnectionCache.asMap().values.count {
            it.status == status && it.serviceName == event.serviceName
        }
        val receivers = plugin.proxy.allPlayers
            .filter { it.hasPermission(CorePermissions.Server.NOTIFY) && it.uniqueId !in ignoringPlayers }

        for (receiver in receivers) {
            if (status == SurfServiceStatus.REACHABLE || cachedAmount < 2) {
                val key = when (status) {
                    SurfServiceStatus.UNREACHABLE -> "core.status.unreachable"
                    SurfServiceStatus.CRASHED -> "core.status.crashed"
                    SurfServiceStatus.REACHABLE -> "core.status.reachable"
                }
                receiver.sendTranslated(key, "server" to event.serviceName)
            } else {
                receiver.sendTranslated(
                    "core.status.repeated",
                    "server" to event.serviceName, "count" to (cachedAmount + 1).toString(), "status" to status.toString(),
                )
            }
        }

        instableConnectionCache.put(random.nextInt(), event)
    }
}