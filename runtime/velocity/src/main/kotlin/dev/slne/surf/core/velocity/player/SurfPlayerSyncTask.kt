package dev.slne.surf.core.velocity.player

import com.github.shynixn.mccoroutine.velocity.launch
import com.velocitypowered.api.proxy.Player
import com.velocitypowered.api.scheduler.ScheduledTask
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.core.client.player.PlayerSessionLifecycle
import dev.slne.surf.core.core.client.player.ProxySessionSync
import dev.slne.surf.core.core.client.player.reassert
import dev.slne.surf.core.core.client.server.ServerHeartbeat
import dev.slne.surf.core.core.common.player.PlayerSessionService
import dev.slne.surf.core.velocity.core.proxy
import dev.slne.surf.core.velocity.plugin
import java.time.OffsetDateTime
import java.util.concurrent.TimeUnit
import kotlin.jvm.optionals.getOrNull
import kotlinx.coroutines.sync.Mutex

val surfPlayerSyncTask = SurfPlayerSyncTask()

/**
 * Repairs the shared sessions of this proxy once a minute, and when a server asks for it: stores
 * the session of every connected player again if Redis lost it, updates its proxy and server, and
 * closes sessions that name this proxy but belong to no open connection (see [ProxySessionSync]).
 */
class SurfPlayerSyncTask {
    private var task: ScheduledTask? = null
    private val running = Mutex()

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
            // Several servers may ask at once after Redis lost its data; one run repairs everyone.
            if (!running.tryLock()) return@launch
            try {
                val currentProxyName = SurfProxyServer.current().name
                for (player in proxy.allPlayers) {
                    repairSession(player, currentProxyName)
                }
                closeStaleSessions(currentProxyName)
            } finally {
                running.unlock()
            }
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

    private suspend fun repairSession(player: Player, currentProxyName: String) {
        if (!player.isActive) return
        val current = VelocityPlayerSessionRegistry[player] ?: return

        val serverName = player.currentServer.getOrNull()?.serverInfo?.name
        // onServer keeps the group in step with the server (resolved only if it changed)
        val moved = serverName?.let { PlayerSessionLifecycle.onServer(current, it) } ?: current
        val updated = moved.copy(currentProxyName = currentProxyName)

        if (!PlayerSessionService.reassert(updated)) return
        if (VelocityPlayerSessionRegistry.replace(player, current, updated)) return

        // The player moved or disconnected while the session was stored.
        val newer = VelocityPlayerSessionRegistry[player]
        if (newer != null) {
            // Put the newer state back: it knows whether the join was announced, which decides
            // whether the leave will be.
            PlayerSessionService.reassert(newer)
        } else {
            PlayerSessionLifecycle.disconnect(updated)
        }
    }

    private suspend fun closeStaleSessions(currentProxyName: String) {
        // In this order: a session is registered before it is stored, so the registry read
        // afterwards knows the owner of every session in the snapshot that still has one.
        val shared = PlayerSessionService.sessions
        val owned = VelocityPlayerSessionRegistry.activeSessionIds()

        val stale = ProxySessionSync.staleSessions(shared, currentProxyName, owned, OffsetDateTime.now())
        if (stale.isNotEmpty()) ServerHeartbeat.closeSessions(stale, "on this proxy but not connected")
    }
}
