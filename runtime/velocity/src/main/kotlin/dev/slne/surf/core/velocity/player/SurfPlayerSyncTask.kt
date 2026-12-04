package dev.slne.surf.core.velocity.player

import com.github.shynixn.mccoroutine.velocity.launch
import com.velocitypowered.api.scheduler.ScheduledTask
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.core.client.player.PlayerSessionLifecycle
import dev.slne.surf.core.core.client.player.ProxySessionSync
import dev.slne.surf.core.core.client.server.ServerHeartbeat
import dev.slne.surf.core.core.common.player.PlayerSessionService
import dev.slne.surf.core.velocity.core.proxy
import dev.slne.surf.core.velocity.plugin
import java.time.OffsetDateTime
import java.util.concurrent.TimeUnit
import kotlin.jvm.optionals.getOrNull
import dev.slne.surf.core.api.SurfCoreApi

val surfPlayerSyncTask = SurfPlayerSyncTask()

/**
 * Repairs the shared sessions of this proxy once a minute: updates the proxy and server of every
 * connected player, writes sessions the shared store lost again, and closes sessions that claim
 * to be on this proxy although this proxy does not track them (see [ProxySessionSync]).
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
            val currentProxyName = SurfCoreApi.currentProxy().name

            for (velocityPlayer in proxy.allPlayers) {
                val current = VelocityPlayerSessionRegistry[velocityPlayer] ?: continue

                val serverName = velocityPlayer.currentServer.getOrNull()
                    ?.serverInfo
                    ?.name

                // onServer keeps the group in step with the server (resolved only if it changed)
                val moved = serverName?.let { PlayerSessionLifecycle.onServer(current, it) } ?: current
                val updated = moved.copy(currentProxyName = currentProxyName)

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

            for (lost in ProxySessionSync.missingSessions(VelocityPlayerSessionRegistry.all(), PlayerSessionService::find)) {
                plugin.logger.info("Restoring the lost session of ${lost.uuid} (${lost.name})")
                PlayerSessionService.put(lost)
            }

            // Evaluated only now, from the registry (which includes logins in progress), so nobody
            // who logged in while the loop above ran is taken for stale.
            val stale = ProxySessionSync.staleSessions(
                shared = PlayerSessionService.sessions,
                proxyName = currentProxyName,
                trackedSessionIds = VelocityPlayerSessionRegistry.all().mapTo(HashSet()) { it.sessionId },
                now = OffsetDateTime.now(),
            )
            if (stale.isNotEmpty()) ServerHeartbeat.closeSessions(stale, "on this proxy but not connected")
        }
    }

    /**
     * On start, before players are accepted: picks the sessions a previous run of this proxy left
     * behind (crash) and closes them in the background, announcing and recording their leave
     * (PSE-05), so a slow microservice does not hold up the start. They are picked right away, so
     * no session of a player who logs in meanwhile is among them; one of those players replacing a
     * leftover session announces its leave on login, and closing it then does nothing.
     */
    fun closeLeftoverSessions(proxyName: String) {
        val leftovers = PlayerSessionService.sessions.filter { it.currentProxyName == proxyName }
        if (leftovers.isEmpty()) return
        plugin.container.launch {
            ServerHeartbeat.closeSessions(leftovers, "left behind by the previous run of $proxyName")
        }
    }
}
