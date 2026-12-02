package dev.slne.surf.core.velocity.player

import com.github.shynixn.mccoroutine.velocity.launch
import com.velocitypowered.api.scheduler.ScheduledTask
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.core.common.player.PlayerSessionService
import dev.slne.surf.core.velocity.core.proxy
import dev.slne.surf.core.velocity.plugin
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet
import java.util.*
import java.util.concurrent.TimeUnit
import kotlin.jvm.optionals.getOrNull

val surfPlayerSyncTask = SurfPlayerSyncTask()

/**
 * Repairs the shared sessions of this proxy once a minute: updates the proxy and server of every
 * connected player and removes sessions of players that claim to be on this proxy but are not.
 */
class SurfPlayerSyncTask {
    private var task: ScheduledTask? = null

    fun start() {
        task = proxy.scheduler
            .buildTask(plugin, Runnable { syncPlayers() })
            .delay(1L, TimeUnit.MINUTES)
            .repeat(1L, TimeUnit.MINUTES)
            .schedule()
    }

    fun stop() {
        task?.cancel()
        task = null
    }

    fun syncPlayers() {
        plugin.container.launch {
            val currentProxyName = SurfProxyServer.current().name
            val velocityPlayers = proxy.allPlayers

            val onlineUuids = ObjectOpenHashSet<UUID>(velocityPlayers.size)

            for (velocityPlayer in velocityPlayers) {
                val uuid = velocityPlayer.uniqueId
                onlineUuids += uuid

                val current = VelocityPlayerSessionRegistry[velocityPlayer] ?: continue

                val serverName = velocityPlayer.currentServer.getOrNull()
                    ?.serverInfo
                    ?.name

                val updated = current.copy(
                    currentProxyName = currentProxyName,
                    currentServerName = serverName ?: current.currentServerName,
                )

                if (updated == current) {
                    continue
                }

                if (PlayerSessionService.replace(current, updated)) {
                    VelocityPlayerSessionRegistry.replace(
                        velocityPlayer,
                        current,
                        updated,
                    )
                }
            }

            val staleSessions = PlayerSessionService.sessions
                .filter { it.currentProxyName == currentProxyName && it.uuid !in onlineUuids }

            for (session in staleSessions) {
                if (!PlayerSessionService.remove(session)) {
                    continue
                }

                plugin.logger.info(
                    "Found invalid player ${session.uuid} (${session.name}), invalidating cache"
                )
            }
        }
    }
}
